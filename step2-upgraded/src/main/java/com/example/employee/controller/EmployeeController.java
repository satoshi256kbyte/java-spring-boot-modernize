package com.example.employee.controller;

import java.util.List;

import jakarta.validation.Valid;

import com.example.employee.dto.EmployeeForm;
import com.example.employee.entity.Department;
import com.example.employee.entity.Employee;
import com.example.employee.service.DepartmentService;
import com.example.employee.service.EmployeeService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    private final DepartmentService departmentService;

    public EmployeeController(EmployeeService employeeService,
            DepartmentService departmentService) {
        this.employeeService = employeeService;
        this.departmentService = departmentService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long departmentId, Model model) {
        List<Employee> employees;
        if (departmentId != null) {
            employees = employeeService.findByDepartmentId(departmentId);
        } else {
            employees = employeeService.findAll();
        }
        model.addAttribute("employees", employees);
        model.addAttribute("departments", departmentService.findAll());
        model.addAttribute("selectedDepartmentId", departmentId);
        return "employees/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("employeeForm", new EmployeeForm());
        model.addAttribute("departments", departmentService.findAll());
        return "employees/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute EmployeeForm employeeForm,
            BindingResult bindingResult, Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("departments", departmentService.findAll());
            return "employees/form";
        }
        try {
            employeeService.create(employeeForm);
            redirectAttributes.addFlashAttribute("successMessage", "社員を登録しました");
            return "redirect:/employees";
        } catch (IllegalArgumentException e) {
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("departments", departmentService.findAll());
            return "employees/form";
        }
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        Employee employee = employeeService.findById(id);
        EmployeeForm form = new EmployeeForm();
        form.setName(employee.getName());
        form.setEmail(employee.getEmail());
        form.setDepartmentId(employee.getDepartment().getId());
        form.setHireDate(employee.getHireDate());
        form.setStatus(employee.getStatus().name());

        model.addAttribute("employeeForm", form);
        model.addAttribute("employeeId", id);
        model.addAttribute("departments", departmentService.findAll());
        return "employees/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
            @Valid @ModelAttribute EmployeeForm employeeForm,
            BindingResult bindingResult, Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("employeeId", id);
            model.addAttribute("departments", departmentService.findAll());
            return "employees/form";
        }
        try {
            employeeService.update(id, employeeForm);
            redirectAttributes.addFlashAttribute("successMessage", "社員情報を更新しました");
            return "redirect:/employees";
        } catch (IllegalArgumentException e) {
            model.addAttribute("employeeId", id);
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("departments", departmentService.findAll());
            return "employees/form";
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        employeeService.delete(id);
        redirectAttributes.addFlashAttribute("successMessage", "社員を削除しました");
        return "redirect:/employees";
    }

    @ModelAttribute("allDepartments")
    public List<Department> allDepartments() {
        return departmentService.findAll();
    }
}
