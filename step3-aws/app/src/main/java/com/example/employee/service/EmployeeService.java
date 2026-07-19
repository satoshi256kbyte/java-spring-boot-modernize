package com.example.employee.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.example.employee.dto.EmployeeForm;
import com.example.employee.entity.Department;
import com.example.employee.entity.Employee;
import com.example.employee.entity.EmployeeStatus;
import com.example.employee.repository.DepartmentRepository;
import com.example.employee.repository.EmployeeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    private final DepartmentRepository departmentRepository;

    private final EmployeePhotoService employeePhotoService;

    public EmployeeService(EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            EmployeePhotoService employeePhotoService) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.employeePhotoService = employeePhotoService;
    }

    public List<Employee> findAll() {
        return employeeRepository.findAll();
    }

    public List<Employee> findByDepartmentId(Long departmentId) {
        return employeeRepository.findByDepartmentId(departmentId);
    }

    public Employee findById(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "社員が見つかりません: id=" + id));
    }

    @Transactional
    public Employee create(EmployeeForm form) {
        validateEmailUnique(form.getEmail(), null);

        Department department = departmentRepository.findById(form.getDepartmentId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "部署が見つかりません: id=" + form.getDepartmentId()));

        Employee employee = new Employee();
        employee.setName(form.getName());
        employee.setEmail(form.getEmail());
        employee.setDepartment(department);
        employee.setHireDate(form.getHireDate());
        employee.setYearsOfService(calculateYearsOfService(form.getHireDate()));
        employee.setStatus(EmployeeStatus.valueOf(form.getStatus()));
        employee.setCreatedAt(LocalDateTime.now());
        employee.setUpdatedAt(LocalDateTime.now());

        if (form.getPhoto() != null && !form.getPhoto().isEmpty()) {
            employee.setPhotoKey(employeePhotoService.store(form.getPhoto()));
        }

        return employeeRepository.save(employee);
    }

    @Transactional
    public Employee update(Long id, EmployeeForm form) {
        Employee employee = findById(id);
        validateEmailUnique(form.getEmail(), id);

        Department department = departmentRepository.findById(form.getDepartmentId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "部署が見つかりません: id=" + form.getDepartmentId()));

        employee.setName(form.getName());
        employee.setEmail(form.getEmail());
        employee.setDepartment(department);
        employee.setHireDate(form.getHireDate());
        employee.setYearsOfService(calculateYearsOfService(form.getHireDate()));
        employee.setStatus(EmployeeStatus.valueOf(form.getStatus()));
        employee.setUpdatedAt(LocalDateTime.now());

        if (form.getPhoto() != null && !form.getPhoto().isEmpty()) {
            String oldPhotoKey = employee.getPhotoKey();
            employee.setPhotoKey(employeePhotoService.store(form.getPhoto()));
            employeePhotoService.delete(oldPhotoKey);
        }

        return employeeRepository.save(employee);
    }

    @Transactional
    public void delete(Long id) {
        Employee employee = findById(id);
        employeeRepository.delete(employee);
    }

    @Transactional
    public int updateAllYearsOfService() {
        List<Employee> activeEmployees = employeeRepository
                .findByStatus(EmployeeStatus.ACTIVE);
        int count = 0;
        for (Employee employee : activeEmployees) {
            int years = calculateYearsOfService(employee.getHireDate());
            if (years != employee.getYearsOfService()) {
                employee.setYearsOfService(years);
                employee.setUpdatedAt(LocalDateTime.now());
                employeeRepository.save(employee);
                count++;
            }
        }
        return count;
    }

    private int calculateYearsOfService(LocalDate hireDate) {
        return (int) ChronoUnit.YEARS.between(hireDate, LocalDate.now());
    }

    private void validateEmailUnique(String email, Long excludeId) {
        boolean exists;
        if (excludeId == null) {
            exists = employeeRepository.existsByEmail(email);
        } else {
            exists = employeeRepository.existsByEmailAndIdNot(email, excludeId);
        }
        if (exists) {
            throw new IllegalArgumentException(
                    "このメールアドレスは既に使用されています: " + email);
        }
    }
}
