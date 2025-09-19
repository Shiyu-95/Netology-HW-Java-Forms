import org.apache.http.NameValuePair;

import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

public class Request {
    private final String method;
    private final String path;
    private final Map<String, String> headers;
    private final InputStream rawBodyStream;
    private final List<NameValuePair> queryParams;
    private final List<NameValuePair> postParams;
    private final List<FormPart> multipartParts;

    public Request(String method, String path, Map<String, String> headers, InputStream rawBodyStream,
                   List<NameValuePair> queryParams, List<NameValuePair> postParams, List<FormPart> multipartParts) {
        this.method = method;
        this.path = path;
        this.headers = Collections.unmodifiableMap(new HashMap<>(headers));
        this.rawBodyStream = rawBodyStream;
        this.queryParams = Collections.unmodifiableList(queryParams);
        this.postParams = Collections.unmodifiableList(postParams);
        this.multipartParts = Collections.unmodifiableList(multipartParts);
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public Optional<String> getHeader(String name) {
        return Optional.ofNullable(headers.get(name.toLowerCase()));
    }

    public InputStream getRawBodyStream() {
        return rawBodyStream;
    }

    public List<NameValuePair> getQueryParams() {
        return queryParams;
    }

    public Optional<String> getQueryParam(String name) {
        return queryParams.stream().filter(param -> param.getName().equalsIgnoreCase(name)).map(NameValuePair::getValue).findFirst();
    }

    public List<String> getQueryParams(String name) {
        return queryParams.stream().filter(param -> param.getName().equalsIgnoreCase(name)).map(NameValuePair::getValue).collect(Collectors.toUnmodifiableList());
    }

    public List<NameValuePair> getPostParams() {
        return postParams;
    }

    public Optional<String> getPostParam(String name) {
        return postParams.stream().filter(param -> param.getName().equalsIgnoreCase(name)).map(NameValuePair::getValue).findFirst();
    }

    public List<String> getPostParams(String name) {
        return postParams.stream().filter(param -> param.getName().equalsIgnoreCase(name)).map(NameValuePair::getValue).collect(Collectors.toUnmodifiableList());
    }

    public List<FormPart> getMultipartParts() {
        return multipartParts;
    }

    public Optional<FormPart> getPart(String name) {
        return multipartParts.stream()
                .filter(part -> part.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    public List<FormPart> getParts(String name) {
        return multipartParts.stream()
                .filter(part -> part.getName().equalsIgnoreCase(name))
                .collect(Collectors.toUnmodifiableList());
    }
}