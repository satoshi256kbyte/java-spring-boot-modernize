package com.example.employee.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.example.employee.dto.EmployeeForm;
import com.example.employee.entity.Department;
import com.example.employee.entity.Employee;
import com.example.employee.entity.EmployeeStatus;
import com.example.employee.repository.DepartmentRepository;
import com.example.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private EmployeePhotoService employeePhotoService;

    @InjectMocks
    private EmployeeService employeeService;

    private Department department;

    private Employee employee;

    @BeforeEach
    void setUp() {
        department = new Department("開発部");
        department.setId(1L);

        employee = new Employee();
        employee.setId(1L);
        employee.setName("田中 太郎");
        employee.setEmail("tanaka@example.com");
        employee.setDepartment(department);
        employee.setHireDate(LocalDate.of(2020, 4, 1));
        employee.setYearsOfService(5);
        employee.setStatus(EmployeeStatus.ACTIVE);
        employee.setCreatedAt(LocalDateTime.now());
        employee.setUpdatedAt(LocalDateTime.now());
    }

    @Test
    @DisplayName("全社員を取得できる")
    void findAll() {
        when(employeeRepository.findAll()).thenReturn(Arrays.asList(employee));
        List<Employee> result = employeeService.findAll();
        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("社員を登録できる")
    void create() {
        EmployeeForm form = new EmployeeForm();
        form.setName("新規 社員");
        form.setEmail("new@example.com");
        form.setDepartmentId(1L);
        form.setHireDate(LocalDate.of(2024, 4, 1));
        form.setStatus("ACTIVE");

        when(employeeRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(department));
        when(employeeRepository.save(any(Employee.class))).thenReturn(employee);

        Employee result = employeeService.create(form);
        assertThat(result).isNotNull();
        verify(employeeRepository).save(any(Employee.class));
    }

    @Test
    @DisplayName("重複メールで例外が発生する")
    void createDuplicateEmail() {
        EmployeeForm form = new EmployeeForm();
        form.setName("新規 社員");
        form.setEmail("tanaka@example.com");
        form.setDepartmentId(1L);
        form.setHireDate(LocalDate.of(2024, 4, 1));
        form.setStatus("ACTIVE");

        when(employeeRepository.existsByEmail("tanaka@example.com")).thenReturn(true);

        assertThatThrownBy(() -> employeeService.create(form))
                .isInstanceOf(IllegalArgumentException.class);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    @DisplayName("社員を削除できる")
    void delete() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        employeeService.delete(1L);
        verify(employeeRepository).delete(employee);
    }
}
