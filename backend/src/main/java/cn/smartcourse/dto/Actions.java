package cn.smartcourse.dto;

import jakarta.validation.constraints.*;

public final class Actions {

    public record Select(@Positive long sectionId) {}

    public record Apply(
        @Positive long sourceEnrollmentId,
        @Positive long targetSectionId,
        @NotBlank @Size(max = 500) String reason
    ) {}

    public record Decision(
        @NotNull @Pattern(regexp = "APPROVE|REJECT") String decision,
        @Size(max = 500) String opinion
    ) {}

    public record Publish(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 8000) String body) {}
}
