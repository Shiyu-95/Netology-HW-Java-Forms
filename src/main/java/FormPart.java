import org.apache.commons.fileupload.FileItem;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public class FormPart {
    private final FileItem fileItem;

    public FormPart(FileItem fileItem) {
        this.fileItem = fileItem;
    }

    public String getName() {
        return fileItem.getFieldName();
    }

    public boolean isFormField() {
        return fileItem.isFormField();
    }

    public Optional<String> getString() throws UnsupportedEncodingException {
        if (isFormField()) {
            return Optional.of(fileItem.getString(StandardCharsets.UTF_8.name()));
        }
        return Optional.empty();
    }

    public Optional<String> getFileName() {
        if (!isFormField()) {
            String fileName = fileItem.getName();
            return Optional.ofNullable(fileName != null && !fileName.isEmpty() ? fileName : null);
        }
        return Optional.empty();
    }

    public InputStream getInputStream() throws IOException {
        return fileItem.getInputStream();
    }

    public long getSize() {
        return fileItem.getSize();
    }

}