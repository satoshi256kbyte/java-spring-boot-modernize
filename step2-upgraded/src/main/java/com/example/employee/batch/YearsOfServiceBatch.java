package com.example.employee.batch;

import com.example.employee.service.EmployeeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class YearsOfServiceBatch {

    private static final Logger LOGGER = LoggerFactory.getLogger(YearsOfServiceBatch.class);

    private final EmployeeService employeeService;

    public YearsOfServiceBatch(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    /**
     * 毎日午前1時に全社員の勤続年数を再計算する。
     */
    @Scheduled(cron = "0 0 1 * * *")
    public void execute() {
        LOGGER.info("勤続年数計算バッチを開始します");
        int updatedCount = employeeService.updateAllYearsOfService();
        LOGGER.info("勤続年数計算バッチが完了しました。更新件数: {}", updatedCount);
    }
}
