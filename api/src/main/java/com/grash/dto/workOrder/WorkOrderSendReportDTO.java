package com.grash.dto.workOrder;

import com.grash.dto.IdDTO;
import com.grash.dto.ReportConfig;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class WorkOrderSendReportDTO {
    private ReportConfig config;
    @Size(max = 5000)
    private String message;
    /**
     * Customers to email the report to, besides the sender who always gets a copy. Optional.
     */
    private List<IdDTO> customers = new ArrayList<>();
}
