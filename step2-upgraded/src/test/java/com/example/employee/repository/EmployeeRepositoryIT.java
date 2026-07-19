package com.example.employee.repository;

import java.util.List;

import com.example.employee.entity.Employee;
import com.example.employee.entity.EmployeeStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EmployeeRepositoryIT {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:5.7")
            .withDatabaseName("employee_db_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private EmployeeRepository employeeRepository;

    @Test
    @DisplayName("部署IDで社員を検索できる")
    void findByDepartmentId() {
        List<Employee> employees = employeeRepository.findByDepartmentId(2L);

        assertThat(employees).isNotEmpty();
        employees.forEach(emp ->
                assertThat(emp.getDepartment().getId()).isEqualTo(2L));
    }

    @Test
    @DisplayName("ステータスで社員を検索できる")
    void findByStatus() {
        List<Employee> activeEmployees = employeeRepository
                .findByStatus(EmployeeStatus.ACTIVE);

        assertThat(activeEmployees).isNotEmpty();
        activeEmployees.forEach(emp ->
                assertThat(emp.getStatus()).isEqualTo(EmployeeStatus.ACTIVE));
    }

    @Test
    @DisplayName("メールアドレスの重複チェックができる")
    void existsByEmail() {
        boolean exists = employeeRepository
                .existsByEmail("tanaka.taro@example.com");

        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("存在しないメールアドレスの重複チェックがfalseを返す")
    void existsByEmailNotFound() {
        boolean exists = employeeRepository
                .existsByEmail("nonexistent@example.com");

        assertThat(exists).isFalse();
    }
}
