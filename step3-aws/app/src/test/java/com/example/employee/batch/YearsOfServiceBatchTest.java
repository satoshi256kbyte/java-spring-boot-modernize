package com.example.employee.batch;

import com.example.employee.service.EmployeeService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class YearsOfServiceBatchTest {

    @Mock
    private EmployeeService employeeService;

    @InjectMocks
    private YearsOfServiceBatch batch;

    @Test
    @DisplayName("バッチ実行時にupdateAllYearsOfServiceが呼ばれる")
    void execute() {
        when(employeeService.updateAllYearsOfService()).thenReturn(5);

        batch.execute();

        verify(employeeService).updateAllYearsOfService();
    }
}
