import org.apache.commons.fileupload.FileItem;
import org.apache.commons.fileupload.FileUploadException;
import org.apache.commons.fileupload.disk.DiskFileItemFactory;
import org.apache.commons.fileupload.servlet.ServletFileUpload;
import org.apache.http.NameValuePair;
import org.apache.http.client.utils.URLEncodedUtils;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Server {
    private static final List<String> ALLOWED_METHODS = List.of("GET", "POST");
    private static final int THREAD_POOL_SIZE = 64;
    private static final int HEADER_LIMIT = 4096;

    private final Map<String, Map<String, Handler>> handlers;
    private final ExecutorService threadPool;

    public Server() {
        this.handlers = new ConcurrentHashMap<>();
        for (String method : ALLOWED_METHODS) {
            handlers.put(method, new ConcurrentHashMap<>());
        }
        this.threadPool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }

    private static void badRequest(BufferedOutputStream out) throws IOException {
        out.write((
                "HTTP/1.1 400 Bad Request\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n" +
                        "\r\n"
        ).getBytes());
        out.flush();
    }

    private static void notFound(BufferedOutputStream out) throws IOException {
        out.write((
                "HTTP/1.1 404 Not Found\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n" +
                        "\r\n"
        ).getBytes());
        out.flush();
    }

    private static int indexOf(byte[] array, byte[] target, int start, int max) {
        outer:
        for (int i = start; i < max - target.length + 1; i++) {
            for (int j = 0; j < target.length; j++) {
                if (array[i + j] != target[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    public void addHandler(String method, String path, Handler handler) {
        if (!ALLOWED_METHODS.contains(method)) {
            System.err.println("Неподдерживаемый метод: " + method + " для пути: " + path);
            return;
        }
        handlers.get(method).put(path, handler);
        System.out.println("Обработчик добавлен для " + method + " " + path);
    }

    public void listen(int port) {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Сервер запущен на порту " + port);
            while (true) {
                try {
                    Socket socket = serverSocket.accept();
                    threadPool.submit(() -> handleConnection(socket));
                } catch (IOException e) {
                    System.err.println("Ошибка при приеме соединения: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("Не удалось запустить сервер на порту " + port + ": " + e.getMessage());
            e.printStackTrace();
        } finally {
            threadPool.shutdown();
        }
    }

    private void handleConnection(Socket socket) {
        try (
                socket;
                BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
                BufferedOutputStream out = new BufferedOutputStream(socket.getOutputStream());
        ) {
            in.mark(HEADER_LIMIT);
            byte[] buffer = new byte[HEADER_LIMIT];
            int readBytes = in.read(buffer);

            if (readBytes == -1) {
                return;
            }

            byte[] requestLineDelimiter = {'\r', '\n'};
            int requestLineEnd = indexOf(buffer, requestLineDelimiter, 0, readBytes);
            if (requestLineEnd == -1) {
                badRequest(out);
                return;
            }

            String[] requestLine = new String(buffer, 0, requestLineEnd).split(" ");
            if (requestLine.length != 3) {
                badRequest(out);
                return;
            }

            String method = requestLine[0];
            String fullUriPath = requestLine[1];

            if (!ALLOWED_METHODS.contains(method)) {
                badRequest(out);
                return;
            }
            if (!fullUriPath.startsWith("/")) {
                badRequest(out);
                return;
            }

            String actualPath;
            String queryString = null;
            int queryStartIndex = fullUriPath.indexOf('?');
            if (queryStartIndex != -1) {
                actualPath = fullUriPath.substring(0, queryStartIndex);
                queryString = fullUriPath.substring(queryStartIndex + 1);
            } else {
                actualPath = fullUriPath;
            }

            List<NameValuePair> queryParams = new ArrayList<>();
            if (queryString != null && !queryString.isEmpty()) {
                queryParams.addAll(URLEncodedUtils.parse(queryString, StandardCharsets.UTF_8));
            }

            byte[] headersDelimiter = {'\r', '\n', '\r', '\n'};
            int headersStart = requestLineEnd + requestLineDelimiter.length;
            int headersEnd = indexOf(buffer, headersDelimiter, headersStart, readBytes);
            if (headersEnd == -1) {
                badRequest(out);
                return;
            }

            in.reset();
            in.skip(headersStart);
            byte[] headersBytes = in.readNBytes(headersEnd - headersStart);
            Map<String, String> parsedHeaders = parseHeaders(new String(headersBytes));
            in.skip(headersDelimiter.length);

            InputStream rawBodyStream = new ByteArrayInputStream(new byte[0]);
            List<NameValuePair> postParams = new ArrayList<>();
            List<FormPart> multipartParts = new ArrayList<>();

            if (!method.equals("GET")) {
                Optional<String> contentLengthOpt = Optional.ofNullable(parsedHeaders.get("content-length"));
                Optional<String> contentTypeOpt = Optional.ofNullable(parsedHeaders.get("content-type"));
                String contentType = contentTypeOpt.orElse("").toLowerCase();

                if (contentLengthOpt.isPresent()) {
                    try {
                        int contentLength = Integer.parseInt(contentLengthOpt.get());

                        if (contentType.startsWith("application/x-www-form-urlencoded")) {
                            byte[] bodyBytes = readFullBody(in, contentLength);
                            rawBodyStream = new ByteArrayInputStream(bodyBytes);
                            String bodyString = new String(bodyBytes, StandardCharsets.UTF_8);
                            postParams.addAll(URLEncodedUtils.parse(bodyString, StandardCharsets.UTF_8));
                        } else if (contentType.startsWith("multipart/form-data")) {

                            DiskFileItemFactory factory = new DiskFileItemFactory();
                            factory.setSizeThreshold(1024 * 1024);
                            factory.setRepository(new File(System.getProperty("java.io.tmpdir")));

                            ServletFileUpload upload = new ServletFileUpload(factory);
                            upload.setSizeMax(100 * 1024 * 1024);
                            upload.setFileSizeMax(50 * 1024 * 1024);

                            org.apache.commons.fileupload.RequestContext uploadContext = new org.apache.commons.fileupload.RequestContext() {
                                @Override
                                public String getCharacterEncoding() {
                                    String charset = "UTF-8";
                                    int charsetIndex = contentType.indexOf("charset=");
                                    if (charsetIndex != -1) {
                                        int endIndex = contentType.indexOf(";", charsetIndex);
                                        if (endIndex == -1) endIndex = contentType.length();
                                        charset = contentType.substring(charsetIndex + "charset=".length(), endIndex).trim();
                                    }
                                    return charset;
                                }

                                @Override
                                public String getContentType() {
                                    return contentTypeOpt.orElse(null);
                                }

                                @Override
                                public int getContentLength() {
                                    return contentLength;
                                }

                                @Override
                                public InputStream getInputStream() {
                                    return in;
                                }
                            };

                            try {
                                List<FileItem> fileItems = upload.parseRequest(uploadContext);
                                for (FileItem item : fileItems) {
                                    multipartParts.add(new FormPart(item));
                                }
                            } catch (FileUploadException e) {
                                System.err.println("Ошибка при парсинге multipart-запроса: " + e.getMessage());
                                badRequest(out);
                                return;
                            }
                        } else {
                            byte[] bodyBytes = readFullBody(in, contentLength);
                            rawBodyStream = new ByteArrayInputStream(bodyBytes);
                        }
                    } catch (NumberFormatException e) {
                        badRequest(out);
                        return;
                    }
                } else {
                    System.err.println("Метод запроса " + method + " не содержит Content-Length. Тело считается пустым.");
                }
            }

            Request request = new Request(method, actualPath, parsedHeaders, rawBodyStream, queryParams, postParams, multipartParts);

            Map<String, Handler> methodHandlers = handlers.get(method);
            if (methodHandlers != null) {
                Handler handler = methodHandlers.get(actualPath);
                if (handler != null) {
                    handler.handle(request, out);
                } else {
                    notFound(out);
                }
            } else {
                notFound(out);
            }

        } catch (IOException e) {
            System.err.println("Ошибка при обработке соединения: " + e.getMessage());
        }
    }

    private byte[] readFullBody(BufferedInputStream in, int contentLength) throws IOException {
        byte[] bodyBytes = new byte[contentLength];
        int totalRead = 0;
        int bytesRead;
        while (totalRead < contentLength && (bytesRead = in.read(bodyBytes, totalRead, contentLength - totalRead)) != -1) {
            totalRead += bytesRead;
        }
        if (totalRead != contentLength) {
            System.err.println("Предупреждение: ожидалось " + contentLength + " байт тела, прочитано " + totalRead);
        }
        return bodyBytes;
    }

    private Map<String, String> parseHeaders(String headersString) {
        Map<String, String> headerMap = new ConcurrentHashMap<>();
        String[] lines = headersString.split("\r\n");
        for (String line : lines) {
            int colonIndex = line.indexOf(":");
            if (colonIndex != -1) {
                String name = line.substring(0, colonIndex).trim().toLowerCase();
                String value = line.substring(colonIndex + 1).trim();
                headerMap.put(name, value);
            }
        }
        return headerMap;
    }
}