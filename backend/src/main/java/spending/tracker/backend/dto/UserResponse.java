package spending.tracker.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

@Data
@Schema(description = "User DTO")
public class UserResponse {

    @Schema(description = "User id", example = "user@example.com", requiredMode = REQUIRED)
    private Long id;

    @Schema(description = "User email", example = "user@example.com", requiredMode = REQUIRED)
    private String email;
}