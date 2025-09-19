import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class Main {
    public static void main(String[] args) {
        final var server = new Server();

        server.addHandler("GET", "/messages", (request, responseStream) -> {
            try {
                String acceptLanguage = request.getHeader("Accept-Language").orElse("Не указан");
                Optional<String> lastParam = request.getQueryParam("last");
                List<String> valueQueryParams = request.getQueryParams("value");

                String responseBody = "Привет от GET /messages! " +
                        "Метод: " + request.getMethod() + ", " +
                        "Путь: " + request.getPath() + ".\n" +
                        "Accept-Language: " + acceptLanguage + ".\n" +
                        "Query Param 'last': " + lastParam.orElse("отсутствует") + ".\n" +
                        "Query Params 'value': " + (valueQueryParams.isEmpty() ? "отсутствуют" : String.join(", ", valueQueryParams)) + ".\n" +
                        "Все Query Params: " + request.getQueryParams().stream()
                        .map(nvp -> nvp.getName() + "=" + nvp.getValue())
                        .collect(Collectors.joining("&")) + "\n";
                byte[] responseBytes = responseBody.getBytes(StandardCharsets.UTF_8);

                sendResponse(responseStream, "200 OK", "text/plain; charset=UTF-8", responseBytes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        server.addHandler("POST", "/messages", (request, responseStream) -> {
            try {
                String rawRequestBody = new String(request.getRawBodyStream().readAllBytes(), StandardCharsets.UTF_8);
                Optional<String> idQueryParam = request.getQueryParam("id");

                Optional<String> titlePostParam = request.getPostParam("title");
                List<String> valuePostParams = request.getPostParams("value");

                String responseBody = "Привет от POST /messages! " +
                        "Метод: " + request.getMethod() + ", " +
                        "Путь: " + request.getPath() + ".\n" +
                        "Query Param 'id': " + idQueryParam.orElse("отсутствует") + ".\n" +
                        "Post Param 'title': " + titlePostParam.orElse("отсутствует") + ".\n" +
                        "Post Params 'value': " + (valuePostParams.isEmpty() ? "отсутствуют" : String.join(", ", valuePostParams)) + ".\n" +
                        "Все Post Params: " + request.getPostParams().stream()
                        .map(nvp -> nvp.getName() + "=" + nvp.getValue())
                        .collect(Collectors.joining("&")) + "\n" +
                        "Сырое тело запроса (первые 200 символов): \n" + rawRequestBody.substring(0, Math.min(rawRequestBody.length(), 200)) +
                        (rawRequestBody.length() > 200 ? "... (слишком длинное для полного вывода)" : "");
                byte[] responseBytes = responseBody.getBytes(StandardCharsets.UTF_8);

                sendResponse(responseStream, "200 OK", "text/plain; charset=UTF-8", responseBytes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        server.addHandler("GET", "/hello", (request, responseStream) -> {
            try {
                Optional<String> nameParam = request.getQueryParam("name");
                String responseBody = "Приветствие от пути /hello! " +
                        "Query Param 'name': " + nameParam.orElse("Мир") + "!";
                byte[] responseBytes = responseBody.getBytes(StandardCharsets.UTF_8);

                sendResponse(responseStream, "200 OK", "text/plain; charset=UTF-8", responseBytes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        server.addHandler("GET", "/", (request, responseStream) -> {
            try {
                Optional<String> greetingParam = request.getQueryParam("greeting");
                String responseBody = "<h1>Добро пожаловать на главную страницу!</h1><p>Вы отправили GET-запрос на корневой путь.</p>" +
                        "<p>Query Param 'greeting': " + greetingParam.orElse("нет") + "</p>";
                byte[] responseBytes = responseBody.getBytes(StandardCharsets.UTF_8);

                sendResponse(responseStream, "200 OK", "text/html; charset=UTF-8", responseBytes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        server.addHandler("POST", "/", (request, responseStream) -> {
            try {
                String responseContentType = "text/plain; charset=UTF-8";
                String rawRequestBody = new String(request.getRawBodyStream().readAllBytes(), StandardCharsets.UTF_8);

                Optional<String> actionQueryParam = request.getQueryParam("action");
                Optional<String> titlePostParam = request.getPostParam("title");
                List<String> valuePostParams = request.getPostParams("value");

                String contentTypeHeader = request.getHeader("Content-Type").orElse("неизвестен");

                String responseBody = "Получен POST-запрос на / с Content-Type: " + contentTypeHeader + ".\n" +
                        "Query Param 'action': " + actionQueryParam.orElse("не указан") + ".\n" +
                        "Post Param 'title': " + titlePostParam.orElse("отсутствует") + ".\n" +
                        "Post Params 'value': " + (valuePostParams.isEmpty() ? "отсутствуют" : String.join(", ", valuePostParams)) + ".\n" +
                        "Все Post Params: " + request.getPostParams().stream()
                        .map(nvp -> nvp.getName() + "=" + nvp.getValue())
                        .collect(Collectors.joining("&")) + "\n" +
                        "Сырое тело запроса (первые 200 символов): \n" + rawRequestBody.substring(0, Math.min(rawRequestBody.length(), 200)) +
                        (rawRequestBody.length() > 200 ? "... (слишком длинное для полного вывода)" : "");

                byte[] responseBytes = responseBody.getBytes(StandardCharsets.UTF_8);

                sendResponse(responseStream, "200 OK", responseContentType, responseBytes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        server.addHandler("POST", "/upload", (request, responseStream) -> {
            try {
                StringBuilder responseBuilder = new StringBuilder();
                responseBuilder.append("Получен POST-запрос на /upload (multipart/form-data).\n");

                responseBuilder.append("Query Param 'id': ").append(request.getQueryParam("id").orElse("отсутствует")).append(".\n");

                if (request.getMultipartParts().isEmpty()) {
                    responseBuilder.append("Тело запроса multipart не содержит частей или не является multipart.\n");
                } else {
                    responseBuilder.append("Всего частей: ").append(request.getMultipartParts().size()).append(".\n");
                    for (FormPart part : request.getMultipartParts()) {
                        responseBuilder.append("  Часть: '").append(part.getName()).append("'\n");
                        if (part.isFormField()) {
                            responseBuilder.append("    Тип: Поле формы\n");
                            responseBuilder.append("    Значение: '").append(part.getString().orElse("")).append("'\n");
                        } else {
                            responseBuilder.append("    Тип: Файл\n");
                            responseBuilder.append("    Имя файла: '").append(part.getFileName().orElse("неизвестно")).append("'\n");
                            responseBuilder.append("    Размер: ").append(part.getSize()).append(" байт\n");

                            part.getFileName().ifPresent(fileName -> {
                                if (!fileName.isEmpty()) {
                                    try {
                                        Path uploadDir = Path.of("./uploads");
                                        if (!Files.exists(uploadDir)) {
                                            Files.createDirectories(uploadDir);
                                        }
                                        Path filePath = uploadDir.resolve(fileName);
                                        Files.copy(part.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);
                                        responseBuilder.append("    Файл сохранен: ").append(filePath.toAbsolutePath()).append("\n");
                                    } catch (IOException e) {
                                        responseBuilder.append("    Ошибка сохранения файла: ").append(e.getMessage()).append("\n");
                                        e.printStackTrace();
                                    }
                                }
                            });
                        }
                    }
                }

                byte[] responseBytes = responseBuilder.toString().getBytes(StandardCharsets.UTF_8);
                sendResponse(responseStream, "200 OK", "text/plain; charset=UTF-8", responseBytes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        server.listen(9999);
    }

    private static void sendResponse(BufferedOutputStream responseStream, String status, String contentType, byte[] body) throws IOException {
        responseStream.write((
                "HTTP/1.1 " + status + "\r\n" +
                        "Content-Type: " + contentType + "\r\n" +
                        "Content-Length: " + body.length + "\r\n" +
                        "Connection: close\r\n" +
                        "\r\n"
        ).getBytes());
        responseStream.write(body);
        responseStream.flush();
    }
}