package edu.uec.utms.directory;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.identity.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/** Directory CRUD: faculties, departments, students, employees, drivers (Phase 1). */
@Service
public class DirectoryService {

    private final FacultyRepository facultyRepository;
    private final DepartmentRepository departmentRepository;
    private final StudentRepository studentRepository;
    private final EmployeeRepository employeeRepository;
    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public DirectoryService(FacultyRepository facultyRepository,
                            DepartmentRepository departmentRepository,
                            StudentRepository studentRepository,
                            EmployeeRepository employeeRepository,
                            DriverRepository driverRepository,
                            UserRepository userRepository,
                            AuditService auditService) {
        this.facultyRepository = facultyRepository;
        this.departmentRepository = departmentRepository;
        this.studentRepository = studentRepository;
        this.employeeRepository = employeeRepository;
        this.driverRepository = driverRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    private static String norm(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Links a directory profile to its login account. An explicit userId always
     * wins; otherwise the profile is matched to a user by email so an admin can
     * onboard a student/employee from the UI (which never sends userIds) and the
     * account just works. Existing links are never overwritten.
     */
    private UUID resolveUserId(UUID requested, String email) {
        if (requested != null) {
            return requested;
        }
        String normalized = norm(email);
        if (normalized == null) {
            return null;
        }
        return userRepository.findByEmail(normalized).map(u -> u.getId()).orElse(null);
    }

    // ------------------------------------------------------------- faculties
    @Transactional(readOnly = true)
    public Page<DirectoryDtos.ReferenceResponse> listFaculties(String q, Pageable pageable) {
        return facultyRepository.search(norm(q), pageable).map(this::toRef);
    }

    @Transactional
    public DirectoryDtos.ReferenceResponse createFaculty(DirectoryDtos.ReferenceRequest request) {
        if (facultyRepository.existsByCodeIgnoreCase(request.code().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Faculty code already exists.");
        }
        Faculty entity = new Faculty();
        entity.setCode(request.code().trim().toUpperCase(Locale.ROOT));
        entity.setName(request.name().trim());
        entity.setActive(request.active() == null || request.active());
        Faculty saved = facultyRepository.save(entity);
        auditService.record(AuditAction.FACULTY_CREATE, "Faculty", saved.getId());
        return toRef(saved);
    }

    @Transactional
    public DirectoryDtos.ReferenceResponse updateFaculty(UUID id, DirectoryDtos.ReferenceRequest request) {
        Faculty entity = facultyRepository.findById(id).orElseThrow(() -> ApiException.notFound("Faculty"));
        entity.setName(request.name().trim());
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        Faculty saved = facultyRepository.save(entity);
        auditService.record(AuditAction.FACULTY_UPDATE, "Faculty", id);
        return toRef(saved);
    }

    @Transactional
    public void deleteFaculty(UUID id) {
        Faculty entity = facultyRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Faculty"));
        facultyRepository.delete(entity);
        flushOrConflict(facultyRepository::flush,
                "This faculty still has students and cannot be deleted.");
        auditService.record(AuditAction.FACULTY_DELETE, "Faculty", id, entity.getCode(), null);
    }

    // ----------------------------------------------------------- departments
    @Transactional(readOnly = true)
    public Page<DirectoryDtos.ReferenceResponse> listDepartments(String q, Pageable pageable) {
        return departmentRepository.search(norm(q), pageable).map(this::toRef);
    }

    @Transactional
    public DirectoryDtos.ReferenceResponse createDepartment(DirectoryDtos.ReferenceRequest request) {
        if (departmentRepository.existsByCodeIgnoreCase(request.code().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Department code already exists.");
        }
        Department entity = new Department();
        entity.setCode(request.code().trim().toUpperCase(Locale.ROOT));
        entity.setName(request.name().trim());
        entity.setActive(request.active() == null || request.active());
        Department saved = departmentRepository.save(entity);
        auditService.record(AuditAction.DEPARTMENT_CREATE, "Department", saved.getId());
        return toRef(saved);
    }

    @Transactional
    public DirectoryDtos.ReferenceResponse updateDepartment(UUID id, DirectoryDtos.ReferenceRequest request) {
        Department entity = departmentRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Department"));
        entity.setName(request.name().trim());
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        Department saved = departmentRepository.save(entity);
        auditService.record(AuditAction.DEPARTMENT_UPDATE, "Department", id);
        return toRef(saved);
    }

    @Transactional
    public void deleteDepartment(UUID id) {
        Department entity = departmentRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Department"));
        departmentRepository.delete(entity);
        flushOrConflict(departmentRepository::flush,
                "This department still has employees and cannot be deleted.");
        auditService.record(AuditAction.DEPARTMENT_DELETE, "Department", id, entity.getCode(), null);
    }

    // -------------------------------------------------------------- students
    @Transactional(readOnly = true)
    public Page<DirectoryDtos.StudentResponse> listStudents(String q, Pageable pageable) {
        return studentRepository.search(norm(q), pageable).map(this::toStudent);
    }

    @Transactional(readOnly = true)
    public DirectoryDtos.StudentResponse getStudent(UUID id) {
        return toStudent(studentRepository.findByIdWithFaculty(id)
                .orElseThrow(() -> ApiException.notFound("Student")));
    }

    @Transactional(readOnly = true)
    public DirectoryDtos.StudentResponse getStudentByUserId(UUID userId) {
        return studentRepository.findByUserId(userId)
                .map(s -> toStudent(studentRepository.findByIdWithFaculty(s.getId()).orElse(s)))
                .orElseThrow(() -> ApiException.notFound("Student profile"));
    }

    @Transactional(readOnly = true)
    public DirectoryDtos.EmployeeResponse getEmployeeByUserId(UUID userId) {
        return employeeRepository.findByUserId(userId)
                .map(e -> toEmployee(employeeRepository.findByIdWithDepartment(e.getId()).orElse(e)))
                .orElseThrow(() -> ApiException.notFound("Employee profile"));
    }

    @Transactional
    public DirectoryDtos.StudentResponse createStudent(DirectoryDtos.StudentRequest request) {
        if (studentRepository.existsByStudentNumberIgnoreCase(request.studentNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Student number already exists.");
        }
        if (studentRepository.existsByEmailIgnoreCase(request.email().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Student email already exists.");
        }
        Student entity = new Student();
        entity.setStudentNumber(request.studentNumber().trim());
        entity.setFullName(request.fullName().trim());
        entity.setFaculty(facultyRepository.findById(request.facultyId())
                .orElseThrow(() -> ApiException.notFound("Faculty")));
        entity.setMobile(request.mobile());
        entity.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        entity.setActive(request.active() == null || request.active());
        entity.setUserId(resolveUserId(request.userId(), request.email()));
        Student saved = studentRepository.save(entity);
        auditService.record(AuditAction.STUDENT_CREATE, "Student", saved.getId(),
                null, MapSnap.of("studentNumber", saved.getStudentNumber(), "email", saved.getEmail()));
        return toStudent(saved);
    }

    @Transactional
    public DirectoryDtos.StudentResponse updateStudent(UUID id, DirectoryDtos.StudentRequest request) {
        Student entity = studentRepository.findByIdWithFaculty(id)
                .orElseThrow(() -> ApiException.notFound("Student"));
        if (!entity.getStudentNumber().equalsIgnoreCase(request.studentNumber().trim())
                && studentRepository.existsByStudentNumberIgnoreCase(request.studentNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Student number already exists.");
        }
        if (!entity.getEmail().equalsIgnoreCase(request.email().trim())
                && studentRepository.existsByEmailIgnoreCase(request.email().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Student email already exists.");
        }
        entity.setStudentNumber(request.studentNumber().trim());
        entity.setFullName(request.fullName().trim());
        entity.setFaculty(facultyRepository.findById(request.facultyId())
                .orElseThrow(() -> ApiException.notFound("Faculty")));
        entity.setMobile(request.mobile());
        entity.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        if (entity.getUserId() == null) {
            entity.setUserId(resolveUserId(request.userId(), request.email()));
        }
        Student saved = studentRepository.save(entity);
        auditService.record(AuditAction.STUDENT_UPDATE, "Student", id);
        return toStudent(saved);
    }

    @Transactional
    public void deactivateStudent(UUID id) {
        Student entity = studentRepository.findById(id).orElseThrow(() -> ApiException.notFound("Student"));
        entity.setActive(false);
        studentRepository.save(entity);
        auditService.record(AuditAction.STUDENT_DEACTIVATE, "Student", id);
    }

    @Transactional
    public void deleteStudent(UUID id) {
        Student entity = studentRepository.findById(id).orElseThrow(() -> ApiException.notFound("Student"));
        studentRepository.delete(entity);
        flushOrConflict(studentRepository::flush,
                "This student still has subscriptions, applications or trips.");
        auditService.record(AuditAction.STUDENT_DELETE, "Student", id, entity.getStudentNumber(),
                null);
    }

    // ------------------------------------------------------------ employees
    @Transactional(readOnly = true)
    public Page<DirectoryDtos.EmployeeResponse> listEmployees(String q, Pageable pageable) {
        return employeeRepository.search(norm(q), pageable).map(this::toEmployee);
    }

    @Transactional(readOnly = true)
    public java.util.List<DirectoryDtos.EmployeeResponse> searchEligibleEmployees(String q) {
        return employeeRepository.searchEligible(norm(q) == null ? "" : norm(q)).stream()
                .map(this::toEmployee).toList();
    }

    @Transactional
    public DirectoryDtos.EmployeeResponse createEmployee(DirectoryDtos.EmployeeRequest request) {
        if (employeeRepository.existsByEmployeeNumberIgnoreCase(request.employeeNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Employee number already exists.");
        }
        if (employeeRepository.existsByEmailIgnoreCase(request.email().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Employee email already exists.");
        }
        Employee entity = new Employee();
        applyEmployee(entity, request);
        Employee saved = employeeRepository.save(entity);
        auditService.record(AuditAction.EMPLOYEE_CREATE, "Employee", saved.getId());
        return toEmployee(saved);
    }

    @Transactional
    public DirectoryDtos.EmployeeResponse updateEmployee(UUID id, DirectoryDtos.EmployeeRequest request) {
        Employee entity = employeeRepository.findByIdWithDepartment(id)
                .orElseThrow(() -> ApiException.notFound("Employee"));
        applyEmployee(entity, request);
        Employee saved = employeeRepository.save(entity);
        auditService.record(AuditAction.EMPLOYEE_UPDATE, "Employee", id);
        return toEmployee(saved);
    }

    @Transactional
    public void deactivateEmployee(UUID id) {
        Employee entity = employeeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Employee"));
        entity.setActive(false);
        employeeRepository.save(entity);
        auditService.record(AuditAction.EMPLOYEE_DEACTIVATE, "Employee", id);
    }

    @Transactional
    public void deleteEmployee(UUID id) {
        Employee entity = employeeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Employee"));
        employeeRepository.delete(entity);
        flushOrConflict(employeeRepository::flush,
                "This employee is referenced by transport data and cannot be deleted.");
        auditService.record(AuditAction.EMPLOYEE_DELETE, "Employee", id, entity.getEmployeeNumber(),
                null);
    }

    private void applyEmployee(Employee entity, DirectoryDtos.EmployeeRequest request) {
        entity.setEmployeeNumber(request.employeeNumber().trim());
        entity.setFullName(request.fullName().trim());
        entity.setDepartment(departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> ApiException.notFound("Department")));
        entity.setMobile(request.mobile());
        entity.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        if (request.transportEligible() != null) {
            entity.setTransportEligible(request.transportEligible());
        }
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        if (request.userId() != null) {
            entity.setUserId(request.userId());
        } else if (entity.getUserId() == null) {
            entity.setUserId(resolveUserId(null, request.email()));
        }
    }

    // --------------------------------------------------------------- drivers
    @Transactional(readOnly = true)
    public Page<DirectoryDtos.DriverResponse> listDrivers(String q, Pageable pageable) {
        return driverRepository.search(norm(q), pageable).map(this::toDriver);
    }

    @Transactional
    public DirectoryDtos.DriverResponse createDriver(DirectoryDtos.DriverRequest request) {
        if (driverRepository.existsByDriverNumberIgnoreCase(request.driverNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Driver number already exists.");
        }
        Driver entity = new Driver();
        applyDriver(entity, request);
        Driver saved = driverRepository.save(entity);
        auditService.record(AuditAction.DRIVER_CREATE, "Driver", saved.getId());
        return toDriver(saved);
    }

    @Transactional
    public DirectoryDtos.DriverResponse updateDriver(UUID id, DirectoryDtos.DriverRequest request) {
        Driver entity = driverRepository.findById(id).orElseThrow(() -> ApiException.notFound("Driver"));
        if (!entity.getDriverNumber().equalsIgnoreCase(request.driverNumber().trim())
                && driverRepository.existsByDriverNumberIgnoreCase(request.driverNumber().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Driver number already exists.");
        }
        applyDriver(entity, request);
        Driver saved = driverRepository.save(entity);
        auditService.record(AuditAction.DRIVER_UPDATE, "Driver", id);
        return toDriver(saved);
    }

    private void applyDriver(Driver entity, DirectoryDtos.DriverRequest request) {
        entity.setDriverNumber(request.driverNumber().trim());
        entity.setFullName(request.fullName().trim());
        entity.setLicenseNumber(request.licenseNumber());
        entity.setMobile(request.mobile());
        entity.setEmail(request.email() == null ? null : request.email().trim().toLowerCase(Locale.ROOT));
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        if (request.userId() != null) {
            entity.setUserId(request.userId());
        } else if (entity.getUserId() == null) {
            entity.setUserId(resolveUserId(null, request.email()));
        }
    }

    @Transactional
    public void deleteDriver(UUID id) {
        Driver entity = driverRepository.findById(id).orElseThrow(() -> ApiException.notFound("Driver"));
        driverRepository.delete(entity);
        flushOrConflict(driverRepository::flush,
                "This driver is still assigned to buses, routes or trips and cannot be deleted.");
        auditService.record(AuditAction.DRIVER_DELETE, "Driver", id, entity.getDriverNumber(), null);
    }

    /** Turns FK violations into a stable 409 instead of a generic integrity error. */
    private void flushOrConflict(Runnable flush, String message) {
        try {
            flush.run();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.CONFLICT, message, e);
        }
    }

    // --------------------------------------------------------------- mappers
    private DirectoryDtos.ReferenceResponse toRef(Faculty f) {
        return new DirectoryDtos.ReferenceResponse(f.getId(), f.getCode(), f.getName(),
                f.isActive(), f.getCreatedAt());
    }

    private DirectoryDtos.ReferenceResponse toRef(Department d) {
        return new DirectoryDtos.ReferenceResponse(d.getId(), d.getCode(), d.getName(),
                d.isActive(), d.getCreatedAt());
    }

    private DirectoryDtos.StudentResponse toStudent(Student s) {
        return new DirectoryDtos.StudentResponse(s.getId(), s.getStudentNumber(), s.getFullName(),
                s.getFaculty().getId(), s.getFaculty().getName(), s.getMobile(), s.getEmail(),
                s.isActive(), s.getCreatedAt());
    }

    private DirectoryDtos.EmployeeResponse toEmployee(Employee e) {
        return new DirectoryDtos.EmployeeResponse(e.getId(), e.getEmployeeNumber(), e.getFullName(),
                e.getDepartment().getId(), e.getDepartment().getName(), e.getMobile(), e.getEmail(),
                e.isTransportEligible(), e.isActive(), e.getCreatedAt());
    }

    private DirectoryDtos.DriverResponse toDriver(Driver d) {
        return new DirectoryDtos.DriverResponse(d.getId(), d.getDriverNumber(), d.getFullName(),
                d.getLicenseNumber(), d.getMobile(), d.getEmail(), d.isActive(), d.getCreatedAt());
    }

    static final class MapSnap {
        private MapSnap() {}

        static java.util.Map<String, Object> of(Object... kv) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (kv[i + 1] != null) {
                    map.put(String.valueOf(kv[i]), kv[i + 1]);
                }
            }
            return map;
        }
    }
}
