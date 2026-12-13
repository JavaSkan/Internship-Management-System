package Internship.Management.System.account.profile;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.UserRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.Principal;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfilePictureControl {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    public record Picture(String contentType, byte[] bytes) { }

    private final AccountRegistry accounts;
    private final UserRepository users;
    private final JdbcTemplate database;

    public ProfilePictureControl(AccountRegistry accounts, UserRepository users, JdbcTemplate database) {
        this.accounts = accounts;
        this.users = users;
        this.database = database;
    }

    public Optional<Picture> picture(Principal principal) {
        UUID userId = accounts.requireUser(principal).getUserId();
        return database.query("SELECT mime_type, image_bytes FROM user_profile_pictures WHERE user_id = ?",
                (row, index) -> new Picture(row.getString(1), row.getBytes(2)), userId).stream().findFirst();
    }

    @Transactional
    public void save(Principal principal, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a JPG or PNG image up to 2 MB.");
        }
        Picture picture = validatedPicture(file);
        UUID userId = lockAccount(principal);
        int updated = database.update("UPDATE user_profile_pictures SET mime_type = ?, image_bytes = ? WHERE user_id = ?",
                picture.contentType(), picture.bytes(), userId);
        if (updated == 0) {
            database.update("INSERT INTO user_profile_pictures (user_id, mime_type, image_bytes) VALUES (?, ?, ?)",
                    userId, picture.contentType(), picture.bytes());
        }
    }

    @Transactional
    public void remove(Principal principal) {
        database.update("DELETE FROM user_profile_pictures WHERE user_id = ?", lockAccount(principal));
    }

    private UUID lockAccount(Principal principal) {
        UUID id = accounts.requireUser(principal).getUserId();
        if (users.lockUser(id).isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue.");
        return id;
    }

    private static Picture validatedPicture(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw invalidImage();
                var reader = readers.next();
                try {
                    String contentType = switch (reader.getFormatName().toLowerCase(java.util.Locale.ROOT)) {
                        case "jpeg" -> MediaType.IMAGE_JPEG_VALUE;
                        case "png" -> MediaType.IMAGE_PNG_VALUE;
                        default -> throw invalidImage();
                    };
                    reader.setInput(input, true, true);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width <= 0 || height <= 0 || (long) width * height > 50_000_000) throw invalidImage();
                    int step = Math.max(1, Math.max(width, height) / 1024);
                    var parameters = reader.getDefaultReadParam();
                    parameters.setSourceSubsampling(step, step, 0, 0);
                    reader.read(0, parameters);
                    return new Picture(contentType, bytes);
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | IllegalArgumentException exception) {
            throw invalidImage();
        }
    }

    private static ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a readable JPG or PNG image up to 2 MB.");
    }
}
