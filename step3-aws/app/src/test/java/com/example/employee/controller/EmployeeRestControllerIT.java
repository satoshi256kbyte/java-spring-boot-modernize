package com.example.employee.controller;

import java.time.LocalDate;

import com.example.employee.dto.EmployeeForm;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("local")
@WithMockUser(username = "admin", roles = "ADMIN")
class EmployeeRestControllerIT {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("employee_db_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(
            DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port",
                () -> redis.getMappedPort(6379));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("GET /api/employees で社員一覧を取得できる")
    void listEmployees() throws Exception {
        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))));
    }

    @Test
    @DisplayName("GET /api/employees/{id} で社員詳細を取得できる")
    void getEmployee() throws Exception {
        mockMvc.perform(get("/api/employees/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @DisplayName("POST /api/employees で社員を登録できる")
    void createEmployee() throws Exception {
        EmployeeForm form = new EmployeeForm();
        form.setName("テスト 社員");
        form.setEmail("test.create.step3@example.com");
        form.setDepartmentId(1L);
        form.setHireDate(LocalDate.of(2024, 4, 1));
        form.setStatus("ACTIVE");

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(form)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("テスト 社員"));
    }

    @Test
    @DisplayName("PUT /api/employees/{id} で社員を更新できる")
    void updateEmployee() throws Exception {
        EmployeeForm form = new EmployeeForm();
        form.setName("更新 社員");
        form.setEmail("tanaka.taro@example.com");
        form.setDepartmentId(1L);
        form.setHireDate(LocalDate.of(2015, 4, 1));
        form.setStatus("ACTIVE");

        mockMvc.perform(put("/api/employees/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(form)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("更新 社員"));
    }

    @Test
    @DisplayName("DELETE /api/employees/{id} で社員を削除できる")
    void deleteEmployee() throws Exception {
        EmployeeForm form = new EmployeeForm();
        form.setName("削除用 社員");
        form.setEmail("delete.step3@example.com");
        form.setDepartmentId(1L);
        form.setHireDate(LocalDate.of(2024, 4, 1));
        form.setStatus("ACTIVE");

        String response = mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(form)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long createdId = objectMapper.readTree(response).get("id").asLong();

        mockMvc.perform(delete("/api/employees/" + createdId))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("GET /api/employees?departmentId=2 で部署別に絞り込める")
    void listByDepartment() throws Exception {
        mockMvc.perform(get("/api/employees").param("departmentId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].departmentId").value(2));
    }
}
