package com.grash.service;

import com.grash.dto.EmailAttachmentDTO;
import com.grash.dto.IdDTO;
import com.grash.dto.ReportConfig;
import com.grash.dto.workOrder.WorkOrderSendReportDTO;
import com.grash.exception.CustomException;
import com.grash.factory.MailServiceFactory;
import com.grash.factory.StorageServiceFactory;
import com.grash.model.*;
import com.grash.model.enums.PermissionEntity;
import com.grash.utils.Helper;
import com.grash.utils.MultipartFileImpl;
import com.grash.utils.PdfReportUtils;
import com.grash.utils.TextDirectionUtils;
import com.grash.utils.Utils;
import com.itextpdf.html2pdf.HtmlConverter;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Renders the work order PDF report (Thymeleaf -> iText) and emails it.
 */
@Service
@RequiredArgsConstructor
public class WorkOrderReportService {
    private final WorkOrderService workOrderService;
    private final UserService userService;
    private final TaskService taskService;
    private final PartQuantityService partQuantityService;
    private final LaborService laborService;
    private final RelationService relationService;
    private final AdditionalCostService additionalCostService;
    private final WorkOrderHistoryService workOrderHistoryService;
    private final WorkOrderDiscrepancyService workOrderDiscrepancyService;
    private final CustomerService customerService;
    private final SpringTemplateEngine thymeleafTemplateEngine;
    private final StorageServiceFactory storageServiceFactory;
    private final MailServiceFactory mailServiceFactory;
    private final BrandingService brandingService;
    private final Environment environment;
    private final MessageSource messageSource;
    private final ResourceBundleMessageSource emailMessageSource;
    private final Utils utils;

    @Value("${mail.enable}")
    private Boolean mailEnabled;

    public boolean isEmailEnabled() {
        return Boolean.TRUE.equals(mailEnabled);
    }

    @Transactional
    public void generatePdfStream(Long id, OwnUser user, ReportConfig config, OutputStream outputStream) {
        generatePdfStream(getViewableWorkOrder(id, user), user, config, outputStream);
    }

    @Transactional
    public String generateReport(Long id, OwnUser user, ReportConfig config) {
        WorkOrder workOrder = getViewableWorkOrder(id, user);
        return storageServiceFactory.getStorageService().uploadAndSign(
                new MultipartFileImpl(generatePdfBytes(workOrder, user, config), "Work Order Report.pdf"),
                "reports/" + user.getCompany().getId());
    }

    public byte[] generatePdfBytes(WorkOrder workOrder, OwnUser user, ReportConfig config) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        generatePdfStream(workOrder, user, config, baos);
        return baos.toByteArray();
    }

    public void generatePdfStream(WorkOrder workOrder, OwnUser user, ReportConfig config,
                                  OutputStream outputStream) {
        StorageService storageService = storageServiceFactory.getStorageService();
        Long id = workOrder.getId();
        GeneralPreferences preferences = user.getCompany().getCompanySettings().getGeneralPreferences();
        Locale locale = Helper.getLocale(user);
        boolean rtl = Helper.isRtl(user.getCompany());
        Optional<OwnUser> creator = workOrder.getCreatedBy() == null ? Optional.empty() :
                userService.findById(workOrder.getCreatedBy());
        List<Task> tasks = config.isTasks() ? taskService.findByWorkOrder(id) : Collections.emptyList();
        Map<Long, String[]> tasksImagesPaths = tasks.stream().collect(Collectors.toMap(Task::getId,
                task -> imagePaths(task.getImages())));

        Map<String, Object> variables = new HashMap<>();
        variables.put("companyName", user.getCompany().getName());
        variables.put("companyPhone", user.getCompany().getPhone());
        variables.put("companyLogo", PdfReportUtils.getImageReportStoragePath(user.getCompany().getLogo()));
        variables.put("currency", preferences.getCurrency().getCode());
        variables.put("utils", utils);
        variables.put("dateFormat", preferences.getDateFormat());
        variables.put("timeZone", preferences.getTimeZone());
        variables.put("assignedTo",
                Helper.enumerate(workOrder.getAssignedTo().stream().map(OwnUser::getFullName).collect(Collectors.toList())));
        variables.put("customers",
                Helper.enumerate(workOrder.getCustomers().stream().map(Customer::getName).collect(Collectors.toList())));
        variables.put("workOrder", workOrder);
        variables.put("primaryUserName", workOrder.getPrimaryUser() == null ? null :
                workOrder.getPrimaryUser().getFullName());
        variables.put("createdBy", creator.<Object>map(OwnUser::getFullName).orElse(null));
        variables.put("tasks", tasks);
        variables.put("tasksImagesPaths", tasksImagesPaths);
        variables.put("labors", config.isCost() ? laborService.findByWorkOrder(id) : Collections.emptyList());
        variables.put("partQuantities", config.isCost() ? partQuantityService.findByWorkOrder(id) :
                Collections.emptyList());
        variables.put("additionalCosts", config.isCost() ? additionalCostService.findByWorkOrder(id) :
                Collections.emptyList());
        variables.put("relations", config.isRelations() ? relationService.findByWorkOrder(id) :
                Collections.emptyList());
        variables.put("workOrderHistories", config.isWorkOrderHistory() ?
                workOrderHistoryService.findByWorkOrder(id) : Collections.emptyList());
        variables.put("discrepancies", config.isWorkOrderInformation() ?
                workOrderDiscrepancyService.findByWorkOrder(id) : Collections.emptyList());
        variables.put("workOrderFilesPaths", config.isFiles() ? imagePaths(workOrder.getFiles()) : new String[0]);
        variables.put("workOrderImagePath", PdfReportUtils.getImageReportStoragePath(workOrder.getImage()));
        // The signature is a storage file; work orders signed before that still carry an inline data URI
        variables.put("signaturePath", workOrder.getSignature() == null ? null : workOrder.getSignature().getPath());
        variables.put("legacySignature", workOrder.getSignature() == null ? workOrder.getLegacySignature() : null);
        variables.put("environment", environment);
        variables.put("messageSource", messageSource);
        variables.put("locale", locale);
        variables.put("dir", rtl ? "rtl" : "ltr");
        variables.put("reportConfig", config);
        variables.put("backgroundColor",
                PdfReportUtils.resolveReportColor(preferences.getColor(), brandingService.getMailBackgroundColor()));

        Context thymeleafContext = new Context(locale);
        thymeleafContext.setVariables(variables);
        String reportHtml = thymeleafTemplateEngine.process("work-order-report.html", thymeleafContext);
        // iText's free layout engine neither shapes Arabic nor reorders RTL runs, so text is pre-shaped into visual
        // order. Done for every report (it is a no-op on LTR text) so Arabic content renders in any company language.
        reportHtml = TextDirectionUtils.transformHtmlText(reportHtml);

        HtmlConverter.convertToPdf(reportHtml, outputStream,
                PdfReportUtils.createReportConverterProperties(storageService::download));
    }

    @Transactional
    public void sendReport(Long id, WorkOrderSendReportDTO request, OwnUser user) {
        WorkOrder workOrder = getViewableWorkOrder(id, user);
        if (!isEmailEnabled())
            throw new CustomException("Email is not configured on this server", HttpStatus.BAD_REQUEST);

        List<Long> customerIds = request.getCustomers() == null ? Collections.emptyList() :
                request.getCustomers().stream().map(IdDTO::getId).filter(Objects::nonNull).collect(Collectors.toList());
        // Customers are looked up within the sender's company, so an id from another tenant is simply ignored
        Set<String> recipients = customerIds.isEmpty() ? new LinkedHashSet<>() :
                customerService.findByCompanyAndIdIn(user.getCompany().getId(), customerIds).stream()
                        .map(Customer::getEmail)
                        .filter(email -> email != null && !email.isBlank())
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!customerIds.isEmpty() && recipients.isEmpty())
            throw new CustomException("None of the selected customers has an email address", HttpStatus.BAD_REQUEST);
        recipients.add(user.getEmail());

        ReportConfig config = request.getConfig() != null ? request.getConfig() : new ReportConfig();
        byte[] pdfBytes = generatePdfBytes(workOrder, user, config);

        Locale locale = Helper.getLocale(user);
        String customMessage = request.getMessage() == null || request.getMessage().isBlank() ? "" :
                HtmlUtils.htmlEscape(request.getMessage().trim()).replace("\n", "<br>");
        String messageBody = emailMessageSource.getMessage("work_order_report_body",
                new Object[]{HtmlUtils.htmlEscape(user.getFullName()), customMessage,
                        HtmlUtils.htmlEscape(workOrder.getTitle())}, locale);
        String subject = emailMessageSource.getMessage("work_order_report_subject", null, locale);

        Map<String, Object> mailVariables = new HashMap<>();
        mailVariables.put("messageBody", messageBody);
        mailServiceFactory.getMailService().sendMessageUsingThymeleafTemplate(
                recipients.toArray(new String[0]), subject, mailVariables, "work-order-report-email.html", locale,
                Collections.singletonList(EmailAttachmentDTO.builder()
                        .attachmentName(emailMessageSource.getMessage("work_order_report", null, locale) + ".pdf")
                        .attachmentData(pdfBytes)
                        .attachmentType("application/pdf")
                        .build()));
    }

    private WorkOrder getViewableWorkOrder(Long id, OwnUser user) {
        WorkOrder workOrder = workOrderService.findById(id)
                .orElseThrow(() -> new CustomException("Not found", HttpStatus.NOT_FOUND));
        if (!(user.getRole().getViewPermissions().contains(PermissionEntity.WORK_ORDERS) &&
                (user.getRole().getViewOtherPermissions().contains(PermissionEntity.WORK_ORDERS)
                        || workOrder.isCreatedBy(user) || workOrder.isAssignedTo(user))))
            throw new CustomException("Access denied", HttpStatus.FORBIDDEN);
        return workOrder;
    }

    private static String[] imagePaths(Collection<File> files) {
        return files == null ? new String[0] : files.stream()
                .map(PdfReportUtils::getImageReportStoragePath)
                .filter(Objects::nonNull)
                .toArray(String[]::new);
    }
}
