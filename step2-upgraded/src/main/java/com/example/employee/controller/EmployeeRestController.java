package com.example.employee.controller;

import java.util.List;
import java.util.stream.Collectors;

import jakarta.validation.Valid;

import com.example.employee.dto.EmployeeForm;
import com.example.employee.dto.EmployeeResponse;
import com.example.employee.entity.Employee;
import com.example.employee.service.EmployeeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employees")
public class EmployeeRestController {

    private final EmployeeService employeeService;

    public EmployeeRestController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    public ResponseEntity<List<EmployeeResponse>> list(
            @RequestParam(required = false) Long departmentId) {
        List<Employee> employees;
        if (departmentId != null) {
            employees = employeeService.findByDepartmentId(departmentId);
        } else {
            employees = employeeService.findAll();
        }
        List<EmployeeResponse> responses = employees.stream()
                .map(EmployeeResponse::fromEntity)
                .collect(Collectors.toList());
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{id}")
    public ResponseEntity<EmployeeResponse> get(@PathVariable Long id) {
        Employee employee = employeeService.findById(id);
        return ResponseEntity.ok(EmployeeResponse.fromEntity(employee));
    }

    @PostMapping
    public ResponseEntity<EmployeeResponse> create(
            @Valid @RequestBody EmployeeForm form) {
        Employee employee = employeeService.create(form);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(EmployeeResponse.fromEntity(employee));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EmployeeResponse> update(@PathVariable Long id,
            @Valid @RequestBody EmployeeForm form) {
        Employee employee = employeeService.update(id, form);
        return ResponseEntity.ok(EmployeeResponse.fromEntity(employee));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        employeeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
