package com.example.employee.controller;

import java.io.InputStream;
import java.net.URLConnection;

import com.example.employee.entity.Employee;
import com.example.employee.service.EmployeePhotoService;
import com.example.employee.service.EmployeeService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EmployeePhotoController {

    private final EmployeeService employeeService;

    private final EmployeePhotoService employeePhotoService;

    public EmployeePhotoController(EmployeeService employeeService,
            EmployeePhotoService employeePhotoService) {
        this.employeeService = employeeService;
        this.employeePhotoService = employeePhotoService;
    }

    @GetMapping("/employees/{id}/photo")
    public ResponseEntity<InputStreamResource> photo(@PathVariable Long id) {
        Employee employee = employeeService.findById(id);
        if (employee.getPhotoKey() == null) {
            return ResponseEntity.notFound().build();
        }

        InputStream in = employeePhotoService.load(employee.getPhotoKey());
        String contentType = URLConnection.guessContentTypeFromName(employee.getPhotoKey());
        return ResponseEntity.ok()
                .contentType(contentType != null
                        ? MediaType.parseMediaType(contentType)
                        : MediaType.APPLICATION_OCTET_STREAM)
                .body(new InputStreamResource(in));
    }
}
