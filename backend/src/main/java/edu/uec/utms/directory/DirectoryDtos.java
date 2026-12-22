package edu.uec.utms.directory;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/** Directory DTOs (API.md §4). */
public final class DirectoryDtos {

    private DirectoryDtos() {}

    // ------------------------------------------------------------ references
    public record ReferenceRequest(
            @NotBlank @Size(max = 32) String code,
            @NotBlank @Size(max = 255) String name,
            Boolean active) {}

    public record ReferenceResponse(UUID id, String code, String name, boolean active,
                                    Instant createdAt) {}

    // -------------------------------------------------------------- students
    public record StudentRequest(
            @NotBlank @Size(max = 32) String studentNumber,
            @NotBlank @Size(max = 255) String fullName,
            @NotNull UUID facultyId,
            @Size(max = 32) String mobile,
            @NotBlank @Email String email,
            Boolean active,
            UUID userId) {}

    public record StudentResponse(UUID id, String studentNumber, String fullName,
                                  UUID facultyId, String facultyName, String mobile,
                                  String email, boolean active, Instant createdAt) {}

    // ------------------------------------------------------------ employees
    public record EmployeeRequest(
            @NotBlank @Size(max = 32) String employeeNumber,
            @NotBlank @Size(max = 255) String fullName,
            @NotNull UUID departmentId,
            @Size(max = 32) String mobile,
            @NotBlank @Email String email,
            Boolean transportEligible,
            Boolean active,
            UUID userId) {}

    public record EmployeeResponse(UUID id, String employeeNumber, String fullName,
                                   UUID departmentId, String departmentName, String mobile,
                                   String email, boolean transportEligible, boolean active,
                                   Instant createdAt) {}

    // --------------------------------------------------------------- drivers
    public record DriverRequest(
            @NotBlank @Size(max = 32) String driverNumber,
            @NotBlank @Size(max = 255) String fullName,
            @Size(max = 64) String licenseNumber,
            @Size(max = 32) String mobile,
            @Email String email,
            Boolean active,
            UUID userId) {}

    public record DriverResponse(UUID id, String driverNumber, String fullName,
                                 String licenseNumber, String mobile, String email,
                                 boolean active, Instant createdAt) {}
}
