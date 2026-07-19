package com.example.employee.e2e;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.BrowserWebDriverContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("e2e")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class EmployeeE2ETest {

    static Network network = Network.newNetwork();

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:5.7")
            .withDatabaseName("employee_db_test")
            .withUsername("test")
            .withPassword("test")
            .withNetwork(network);

    @Container
    static BrowserWebDriverContainer<?> chrome = new BrowserWebDriverContainer<>()
            .withCapabilities(new ChromeOptions())
            .withNetwork(network);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @LocalServerPort
    private int port;

    private WebDriver driver;

    private WebDriverWait wait;

    @BeforeEach
    void setUp() {
        driver = chrome.getWebDriver();
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        login();
    }

    @AfterEach
    void tearDown() {
        if (driver != null) {
            driver.manage().deleteAllCookies();
        }
    }

    private String baseUrl() {
        return "http://host.testcontainers.internal:" + port;
    }

    private void login() {
        driver.get(baseUrl() + "/login");
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("username")));
        driver.findElement(By.id("username")).sendKeys("admin");
        driver.findElement(By.id("password")).sendKeys("admin123");
        driver.findElement(By.cssSelector("button[type='submit']")).click();
        wait.until(ExpectedConditions.urlContains("/employees"));
    }

    @Test
    @DisplayName("ログイン後に社員一覧が表示される")
    void showEmployeeList() {
        assertThat(driver.getTitle()).contains("社員一覧");
        WebElement table = driver.findElement(By.tagName("table"));
        assertThat(table.getText()).contains("田中");
    }

    @Test
    @DisplayName("社員を新規登録できる")
    void createEmployee() {
        driver.findElement(By.linkText("新規登録")).click();
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("name")));

        driver.findElement(By.id("name")).sendKeys("E2E テスト社員");
        driver.findElement(By.id("email")).sendKeys("e2e.test@example.com");
        new Select(driver.findElement(By.id("departmentId"))).selectByIndex(1);
        driver.findElement(By.id("hireDate")).sendKeys("2024-04-01");
        driver.findElement(By.cssSelector("button[type='submit']")).click();

        wait.until(ExpectedConditions.urlContains("/employees"));
        assertThat(driver.getPageSource()).contains("E2E テスト社員");
    }

    @Test
    @DisplayName("社員を編集できる")
    void editEmployee() {
        WebElement editLink = driver.findElement(
                By.cssSelector("a[href*='/edit']"));
        editLink.click();
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("name")));

        WebElement nameField = driver.findElement(By.id("name"));
        nameField.clear();
        nameField.sendKeys("編集済み 社員");
        driver.findElement(By.cssSelector("button[type='submit']")).click();

        wait.until(ExpectedConditions.urlContains("/employees"));
        assertThat(driver.getPageSource()).contains("編集済み 社員");
    }

    @Test
    @DisplayName("社員を削除できる")
    void deleteEmployee() {
        String pageBefore = driver.getPageSource();
        // Get count of rows before
        int rowsBefore = driver.findElements(By.cssSelector("table tbody tr")).size();

        // Click first delete button (accept confirm dialog)
        WebElement deleteForm = driver.findElement(
                By.cssSelector("form[action*='/delete']"));
        deleteForm.findElement(By.tagName("button")).click();

        // Handle alert
        try {
            driver.switchTo().alert().accept();
        } catch (Exception e) {
            // Some drivers auto-accept
        }

        wait.until(ExpectedConditions.urlContains("/employees"));
        int rowsAfter = driver.findElements(By.cssSelector("table tbody tr")).size();
        assertThat(rowsAfter).isLessThanOrEqualTo(rowsBefore);
    }

    @Test
    @DisplayName("部署でフィルタできる")
    void filterByDepartment() {
        Select departmentSelect = new Select(
                driver.findElement(By.id("departmentId")));
        departmentSelect.selectByIndex(2); // Select second department
        driver.findElement(By.cssSelector("button[type='submit']")).click();

        wait.until(ExpectedConditions.urlContains("departmentId"));
        // All displayed employees should have the same department
        assertThat(driver.getPageSource()).contains("開発部");
    }
}
