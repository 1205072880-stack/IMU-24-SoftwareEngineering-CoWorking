package com.java_project.reggie.forum;

import lombok.Value;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;

import static com.java_project.reggie.forum.ForumException.invalid;

@Value
class ForumPhoto {
    static final int MAX_FILES = 3;
    static final int MAX_UPLOAD_BYTES = 900 * 1024;

    String mediaType;
    byte[] bytes;

    static ForumPhoto read(MultipartFile upload) {
        if (upload.isEmpty() || upload.getSize() > MAX_UPLOAD_BYTES) {
            throw invalid("每张论坛图片须小于 900 KB");
        }
        try (InputStream input = upload.getInputStream();
             ImageInputStream image = ImageIO.createImageInputStream(input)) {
            if (image == null) {
                throw invalid("图片无法读取");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) {
                throw invalid("请上传有效的 JPG 或 PNG 图片");
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!"jpeg".equals(format) && !"png".equals(format)) {
                    throw invalid("论坛只接收 JPG 和 PNG 图片");
                }
                reader.setInput(image, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width > 4096 || height > 4096 || (long) width * height > 10_000_000) {
                    throw invalid("图片尺寸过大，请缩小后重试");
                }
                // Encode only decoded pixels. Strip metadata and ignore the supplied file name and MIME type.
                BufferedImage pixels = reader.read(0);
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(pixels, format, output) || output.size() > 2 * 1024 * 1024) {
                    throw invalid("图片处理后过大，请换一张图片");
                }
                return new ForumPhoto("image/" + format, output.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException exception) {
            throw invalid("图片无法处理，请换一张图片");
        }
    }
}
