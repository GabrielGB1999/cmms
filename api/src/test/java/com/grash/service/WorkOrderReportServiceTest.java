package com.grash.service;

import com.grash.dto.EmailAttachmentDTO;
import com.grash.dto.IdDTO;
import com.grash.dto.ReportConfig;
import com.grash.dto.workOrder.WorkOrderSendReportDTO;
import com.grash.exception.CustomException;
import com.grash.factory.MailServiceFactory;
import com.grash.factory.StorageServiceFactory;
import com.grash.model.*;
import com.grash.model.enums.*;
import com.grash.utils.PdfReportUtils;
import com.grash.utils.Utils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import com.grash.model.Currency;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Ported from upstream WorkOrderServiceTest (GeneratePdfBytes, GetImageReportStoragePath, OptimizeImageForPdf,
 * SendReport/GenerateReport not found and denied), adapted to this fork's WorkOrderReportService.
 */
@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class WorkOrderReportServiceTest {

    private static final String EMPTY_PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

    @Mock
    private WorkOrderService workOrderService;
    @Mock
    private UserService userService;
    @Mock
    private TaskService taskService;
    @Mock
    private PartQuantityService partQuantityService;
    @Mock
    private LaborService laborService;
    @Mock
    private RelationService relationService;
    @Mock
    private AdditionalCostService additionalCostService;
    @Mock
    private WorkOrderHistoryService workOrderHistoryService;
    @Mock
    private WorkOrderDiscrepancyService workOrderDiscrepancyService;
    @Mock
    private CustomerService customerService;
    @Mock
    private SpringTemplateEngine thymeleafTemplateEngine;
    @Mock
    private StorageServiceFactory storageServiceFactory;
    @Mock
    private StorageService storageService;
    @Mock
    private MailServiceFactory mailServiceFactory;
    @Mock
    private MailService mailService;
    @Mock
    private BrandingService brandingService;
    @Mock
    private Environment environment;
    @Mock
    private MessageSource messageSource;

    private WorkOrderReportService service;
    private Company company;
    private OwnUser user;
    private Role role;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource emailMessageSource = new ResourceBundleMessageSource();
        emailMessageSource.setBasename("mailMessages");
        emailMessageSource.setDefaultEncoding("UTF-8");
        service = new WorkOrderReportService(workOrderService, userService, taskService, partQuantityService,
                laborService, relationService, additionalCostService, workOrderHistoryService,
                workOrderDiscrepancyService, customerService, thymeleafTemplateEngine, storageServiceFactory,
                mailServiceFactory, brandingService, environment, messageSource, emailMessageSource, new Utils());
        ReflectionTestUtils.setField(service, "mailEnabled", true);

        CompanySettings companySettings = new CompanySettings();
        companySettings.setId(1L);
        GeneralPreferences generalPreferences = new GeneralPreferences(companySettings);
        Currency currency = new Currency();
        currency.setId(1L);
        currency.setCode("$");
        currency.setName("USD");
        generalPreferences.setCurrency(currency);
        companySettings.setGeneralPreferences(generalPreferences);
        SubscriptionPlan plan = SubscriptionPlan.builder().id(1L).name("Pro").features(new HashSet<>()).build();
        company = new Company("TestCo", 10, Subscription.builder().id(1L).subscriptionPlan(plan).build());
        company.setId(1L);
        company.setCompanySettings(companySettings);

        role = Role.builder()
                .id(1L)
                .name("Admin")
                .roleType(RoleType.ROLE_CLIENT)
                .code(RoleCode.ADMIN)
                .viewPermissions(new HashSet<>(Collections.singletonList(PermissionEntity.WORK_ORDERS)))
                .viewOtherPermissions(new HashSet<>(Collections.singletonList(PermissionEntity.WORK_ORDERS)))
                .build();

        user = buildUser(1L);
        user.setFirstName("John");
        user.setLastName("Doe");
        user.setEmail("john@test.com");
    }

    private WorkOrder buildWorkOrder(Long id) {
        WorkOrder wo = new WorkOrder();
        wo.setId(id);
        wo.setTitle("Test WO");
        wo.setDescription("desc");
        wo.setPriority(Priority.NONE);
        wo.setStatus(Status.OPEN);
        wo.setCompany(company);
        wo.setCreatedBy(user.getId());
        wo.setAssignedTo(new ArrayList<>());
        wo.setCustomers(new ArrayList<>());
        wo.setFiles(new ArrayList<>());
        return wo;
    }

    private OwnUser buildUser(Long id) {
        OwnUser u = new OwnUser();
        u.setId(id);
        u.setFirstName("U" + id);
        u.setLastName("L" + id);
        u.setEmail("u" + id + "@test.com");
        u.setRole(role);
        u.setCompany(company);
        u.setEnabled(true);
        return u;
    }

    private Customer buildCustomer(Long id, String email) {
        Customer c = new Customer();
        c.setId(id);
        c.setName("Cust" + id);
        c.setCompany(company);
        c.setEmail(email);
        return c;
    }

    private static IdDTO id(long id) {
        IdDTO dto = new IdDTO();
        dto.setId(id);
        return dto;
    }

    private static com.grash.model.File file(String name, String path) {
        com.grash.model.File f = new com.grash.model.File();
        f.setName(name);
        f.setPath(path);
        return f;
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", baos);
        return baos.toByteArray();
    }

    @Nested
    class GeneratePdfBytes {

        private WorkOrder wo;
        private ReportConfig config;

        @BeforeEach
        void init() {
            wo = buildWorkOrder(1L);
            wo.setPrimaryUser(buildUser(50L));
            wo.setAssignedTo(new ArrayList<>(List.of(buildUser(20L))));
            wo.setCustomers(new ArrayList<>(List.of(buildCustomer(60L, "c@test.com"))));
            config = new ReportConfig();
            when(storageServiceFactory.getStorageService()).thenReturn(storageService);
            lenient().when(userService.findById(user.getId())).thenReturn(Optional.of(user));
            lenient().when(taskService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(partQuantityService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(laborService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(relationService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(additionalCostService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(workOrderHistoryService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(workOrderDiscrepancyService.findByWorkOrder(1L)).thenReturn(Collections.emptyList());
            lenient().when(brandingService.getMailBackgroundColor()).thenReturn("#5569ff");
            lenient().when(thymeleafTemplateEngine.process(eq("work-order-report.html"), any(Context.class)))
                    .thenReturn("<html><body><p>report</p></body></html>");
        }

        private Context render() {
            byte[] result = service.generatePdfBytes(wo, user, config);
            assertNotNull(result);
            assertTrue(result.length > 0);
            ArgumentCaptor<Context> captor = ArgumentCaptor.forClass(Context.class);
            verify(thymeleafTemplateEngine).process(eq("work-order-report.html"), captor.capture());
            return captor.getValue();
        }

        private String colorFor(String companyColor) {
            company.getCompanySettings().getGeneralPreferences().setColor(companyColor);
            return (String) render().getVariable("backgroundColor");
        }

        @Test
        void returnsNonNullPdfBytes() {
            render();
        }

        @Test
        void allConfigDisabled_skipsSectionQueries() {
            config.setCost(false);
            config.setWorkOrderHistory(false);
            config.setRelations(false);
            config.setFiles(false);
            config.setTasks(false);
            config.setWorkOrderInformation(false);

            render();

            verify(partQuantityService, never()).findByWorkOrder(anyLong());
            verify(laborService, never()).findByWorkOrder(anyLong());
            verify(relationService, never()).findByWorkOrder(anyLong());
            verify(additionalCostService, never()).findByWorkOrder(anyLong());
            verify(workOrderHistoryService, never()).findByWorkOrder(anyLong());
            verify(taskService, never()).findByWorkOrder(anyLong());
            verify(workOrderDiscrepancyService, never()).findByWorkOrder(anyLong());
        }

        @Test
        void createdByNull_skipsCreatorLookup() {
            wo.setCreatedBy(null);
            render();
            verify(userService, never()).findById(anyLong());
        }

        @Test
        void createdByNotNull_queriesCreator() {
            render();
            verify(userService).findById(user.getId());
        }

        @Test
        void primaryUserNull_doesNotThrow() {
            wo.setPrimaryUser(null);
            assertNull(render().getVariable("primaryUserName"));
        }

        @Test
        void workOrderHasImage_setsStoragePathInContext() {
            wo.setImage(file("wo-image.png", "images/wo-image.png"));
            assertEquals("images/wo-image.png", render().getVariable("workOrderImagePath"));
        }

        @Test
        void workOrderHasNoImage_workOrderImagePathNull() {
            assertNull(render().getVariable("workOrderImagePath"));
        }

        @Test
        void companyHasLogo_setsStoragePathInContext() {
            company.setLogo(file("logo.png", "logos/logo.png"));
            assertEquals("logos/logo.png", render().getVariable("companyLogo"));
        }

        @Test
        void companyHasNoLogo_companyLogoNull() {
            assertNull(render().getVariable("companyLogo"));
        }

        @Test
        void tasksWithImages_setStoragePathsInContext() {
            Task task = new Task();
            task.setId(10L);
            task.setTaskBase(TaskBase.builder().label("Inspection").build());
            task.setImages(new ArrayList<>(List.of(file("task-img.png", "images/task-img.png"),
                    file("task-img2.png", "images/task-img2.png"))));
            when(taskService.findByWorkOrder(1L)).thenReturn(List.of(task));

            Map<Long, String[]> paths = (Map<Long, String[]>) render().getVariable("tasksImagesPaths");

            assertArrayEquals(new String[]{"images/task-img.png", "images/task-img2.png"}, paths.get(10L));
        }

        @Test
        void tasksWithNoImages_emptyTaskImagePaths() {
            Task task = new Task();
            task.setId(10L);
            task.setTaskBase(TaskBase.builder().label("Check").build());
            task.setImages(new ArrayList<>());
            when(taskService.findByWorkOrder(1L)).thenReturn(List.of(task));

            Map<Long, String[]> paths = (Map<Long, String[]>) render().getVariable("tasksImagesPaths");

            assertEquals(0, paths.get(10L).length);
            verify(storageService, never()).generateSignedUrl(any(com.grash.model.File.class), anyLong());
        }

        @Test
        void workOrderWithFiles_onlyImagesIncludedAsStoragePaths() {
            wo.setFiles(new ArrayList<>(List.of(file("report.jpg", "files/report.jpg"),
                    file("manual.pdf", "files/manual.pdf"))));
            assertArrayEquals(new String[]{"files/report.jpg"},
                    (String[]) render().getVariable("workOrderFilesPaths"));
        }

        @Test
        void workOrderWithNoFiles_noFilePaths() {
            assertEquals(0, ((String[]) render().getVariable("workOrderFilesPaths")).length);
            verify(storageService, never()).generateSignedUrl(any(com.grash.model.File.class), anyLong());
        }

        @Test
        void signatureFile_passedAsStoragePath_neverAsSignedUrl() {
            wo.setSignature(file("signature.png", "signatures/1/signature.png"));
            ReflectionTestUtils.setField(wo, "legacySignature", "data:image/png;base64,old");

            Context ctx = render();

            assertEquals("signatures/1/signature.png", ctx.getVariable("signaturePath"));
            assertNull(ctx.getVariable("legacySignature"));
            verify(storageService, never()).generateSignedUrl(any(com.grash.model.File.class), anyLong());
            verify(storageService, never()).generateSignedUrl(anyString(), anyLong());
        }

        @Test
        void legacySignature_usedWhenNoSignatureFile() {
            ReflectionTestUtils.setField(wo, "legacySignature", "data:image/png;base64," + EMPTY_PNG_BASE64);

            Context ctx = render();

            assertNull(ctx.getVariable("signaturePath"));
            assertEquals("data:image/png;base64," + EMPTY_PNG_BASE64, ctx.getVariable("legacySignature"));
        }

        @Test
        void templateContextContainsExpectedVariables() {
            Context ctx = render();
            assertEquals(company.getName(), ctx.getVariable("companyName"));
            assertEquals(company.getPhone(), ctx.getVariable("companyPhone"));
            assertEquals(wo, ctx.getVariable("workOrder"));
            assertEquals(config, ctx.getVariable("reportConfig"));
            assertEquals("ltr", ctx.getVariable("dir"));
            assertNotNull(ctx.getVariable("locale"));
            assertNotNull(ctx.getVariable("tasks"));
            assertNotNull(ctx.getVariable("environment"));
            assertNotNull(ctx.getVariable("messageSource"));
            assertNotNull(ctx.getVariable("utils"));
        }

        @Test
        void arabicCompany_rendersRtl() {
            company.getCompanySettings().getGeneralPreferences().setLanguage(Language.AR);
            assertEquals("rtl", render().getVariable("dir"));
        }

        @Test
        void costDataIncluded_whenCostEnabled() {
            render();
            verify(partQuantityService).findByWorkOrder(1L);
            verify(laborService).findByWorkOrder(1L);
            verify(additionalCostService).findByWorkOrder(1L);
        }

        @Test
        void relationsIncluded_whenRelationsEnabled() {
            render();
            verify(relationService).findByWorkOrder(1L);
        }

        @Test
        void workOrderHistoryIncluded_whenHistoryEnabled() {
            render();
            verify(workOrderHistoryService).findByWorkOrder(1L);
        }

        @Test
        void companyColorAppliedAsBackgroundColor() {
            assertEquals("#ff0000", colorFor("#FF0000"));
        }

        @Test
        void defaultBackgroundColorUsedWhenCompanyColorBlank() {
            assertEquals("#5569ff", colorFor(""));
        }

        @Test
        void invalidCompanyColor_fallsBackToBrandingDefault() {
            assertEquals("#5569ff", colorFor("not-a-color"));
        }

        @Test
        void styleInjectionInCompanyColor_fallsBackToBrandingDefault() {
            assertEquals("#5569ff", colorFor("red; background:url(x)"));
        }

        @Test
        void functionalRgbColor_resolvedToHex() {
            assertEquals("#10b981", colorFor("rgb(16, 185, 129)"));
        }

        @Test
        void rgbaColor_alphaIgnored() {
            assertEquals("#ff4500", colorFor("rgba(255, 69, 0, 0.4)"));
        }

        @Test
        void namedColorWithSpaces_resolvedToHex() {
            assertEquals("#ff4500", colorFor("Orange Red"));
        }

        @Test
        void eightDigitHexColor_alphaStripped() {
            assertEquals("#5569ff", colorFor("#5569FF22"));
        }

        @Test
        void shortHexColor_expandedToSixDigits() {
            assertEquals("#ff0000", colorFor("#F00"));
        }

        @Test
        void assignedToEnumeratedCorrectly() {
            OwnUser alice = buildUser(20L);
            alice.setFirstName("Alice");
            alice.setLastName("Smith");
            OwnUser bob = buildUser(21L);
            bob.setFirstName("Bob");
            bob.setLastName("Jones");
            wo.setAssignedTo(new ArrayList<>(List.of(alice, bob)));

            String assignedTo = (String) render().getVariable("assignedTo");

            assertTrue(assignedTo.contains("Alice Smith"));
            assertTrue(assignedTo.contains("Bob Jones"));
        }

        @Test
        void customersEnumeratedCorrectly() {
            Customer acme = buildCustomer(60L, null);
            acme.setName("Acme Corp");
            Customer globex = buildCustomer(61L, null);
            globex.setName("Globex Inc");
            wo.setCustomers(new ArrayList<>(List.of(acme, globex)));

            String customers = (String) render().getVariable("customers");

            assertTrue(customers.contains("Acme Corp"));
            assertTrue(customers.contains("Globex Inc"));
        }

        @Test
        void storagePathImage_downloadsFromStorageAndEmbeds() throws IOException {
            when(storageService.download("images/company 42/wo image.png")).thenReturn(png(10, 10));
            when(thymeleafTemplateEngine.process(eq("work-order-report.html"), any(Context.class)))
                    .thenReturn("<html><body><p>report</p><img data-storage-path=\"images/company 42/wo image.png\"/>"
                            + "</body></html>");

            render();

            verify(storageService).download("images/company 42/wo image.png");
        }

        @Test
        void dataUriImage_fallsThroughToDefaultTagWorker() {
            when(thymeleafTemplateEngine.process(eq("work-order-report.html"), any(Context.class)))
                    .thenReturn("<html><body><p>report</p><img src=\"data:image/png;base64," + EMPTY_PNG_BASE64
                            + "\"/></body></html>");

            render();

            verify(storageService, never()).download(anyString());
        }

        @Test
        void missingStorageImage_doesNotFailReport() {
            when(storageService.download("images/gone.png")).thenThrow(new RuntimeException("404"));
            when(thymeleafTemplateEngine.process(eq("work-order-report.html"), any(Context.class)))
                    .thenReturn("<html><body><p>report</p><img data-storage-path=\"images/gone.png\"/></body></html>");

            render();
        }

        @Test
        void oversizedPng_replacedWithPlaceholderWithoutOom() {
            when(storageService.download("images/huge.png")).thenReturn(fakeHugePng());
            when(thymeleafTemplateEngine.process(eq("work-order-report.html"), any(Context.class)))
                    .thenReturn("<html><body><p>report</p><img data-storage-path=\"images/huge.png\"/></body></html>");

            render();
        }
    }

    private static byte[] fakeHugePng() {
        byte[] png = new byte[33];
        png[0] = (byte) 0x89;
        png[1] = 'P';
        png[2] = 'N';
        png[3] = 'G';
        png[4] = '\r';
        png[5] = '\n';
        png[6] = 0x1A;
        png[7] = '\n';
        png[18] = 0x27;
        png[19] = 0x10;
        png[22] = 0x27;
        png[23] = 0x10;
        return png;
    }

    @Nested
    class GetImageReportStoragePath {

        @Test
        void nullFile_returnsNull() {
            assertNull(PdfReportUtils.getImageReportStoragePath(null));
        }

        @Test
        void nullPath_returnsNull() {
            assertNull(PdfReportUtils.getImageReportStoragePath(file("photo.png", null)));
        }

        @Test
        void nonImageExtension_returnsNull() {
            assertNull(PdfReportUtils.getImageReportStoragePath(file("document.pdf", "files/document.pdf")));
        }

        @Test
        void imageFile_returnsRawStoragePath() {
            assertEquals("images/photo.jpg",
                    PdfReportUtils.getImageReportStoragePath(file("photo.jpg", "images/photo.jpg")));
        }

        @Test
        void pathWithSpacesAndParens_staysUnencoded() {
            assertEquals("company 42/logo (4).png",
                    PdfReportUtils.getImageReportStoragePath(file("logo (4).png", "company 42/logo (4).png")));
        }

        @Test
        void pathWithPlusSign_staysUnencoded() {
            assertEquals("images/a+b.png", PdfReportUtils.getImageReportStoragePath(file("a+b.png", "images/a+b.png")));
        }

        @Test
        void allSupportedExtensions_areAccepted() {
            for (String ext : new String[]{"jpg", "jpeg", "jpe", "png", "gif", "webp", "bmp", "tif", "tiff", "svg",
                    "ico", "avif", "heic", "heif", "jfif"}) {
                assertEquals("images/image." + ext,
                        PdfReportUtils.getImageReportStoragePath(file("image." + ext, "images/image." + ext)), ext);
            }
        }

        @Test
        void caseInsensitiveExtension() {
            assertEquals("images/Photo.PNG",
                    PdfReportUtils.getImageReportStoragePath(file("Photo.PNG", "images/Photo.PNG")));
        }
    }

    @Nested
    class OptimizeImageForPdf {

        /**
         * A PNG cut off in the middle of its IDAT payload, so the zlib stream never terminates.
         */
        private byte[] truncatedPng() throws IOException {
            byte[] png = png(10, 10);
            assertTrue(png.length > 48);
            return Arrays.copyOf(png, 48);
        }

        @Test
        void validSmallPng_returnsRawBytes() throws IOException {
            byte[] png = png(10, 10);
            assertArrayEquals(png, PdfReportUtils.optimizeImageForPdf(png, "photo.png"));
        }

        @Test
        void largeImage_downscaledToMaxDimension() throws IOException {
            // noise, so the downscaled JPEG is smaller than the source (as with a real photo)
            BufferedImage noisy = new BufferedImage(3200, 400, BufferedImage.TYPE_INT_RGB);
            Random random = new Random(42);
            for (int x = 0; x < 3200; x++) for (int y = 0; y < 400; y++) noisy.setRGB(x, y, random.nextInt());
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(noisy, "png", baos);
            byte[] big = baos.toByteArray();

            byte[] result = PdfReportUtils.optimizeImageForPdf(big, "wide.png");

            BufferedImage scaled = ImageIO.read(new java.io.ByteArrayInputStream(result));
            assertEquals(1600, scaled.getWidth());
            assertEquals(200, scaled.getHeight());
        }

        @Test
        void nonImageExtension_skipsOptimization() {
            byte[] bytes = {1, 2, 3, 4};
            assertArrayEquals(bytes, PdfReportUtils.optimizeImageForPdf(bytes, "document.txt"));
        }

        @Test
        void oversizedDimensionsPng_returnsPlaceholder() {
            assertArrayEquals(Base64.getDecoder().decode(EMPTY_PNG_BASE64),
                    PdfReportUtils.optimizeImageForPdf(fakeHugePng(), "huge.png"));
        }

        @Test
        void corruptSmallPng_returnsRawBytesForItextToAttempt() throws IOException {
            byte[] truncated = truncatedPng();
            assertArrayEquals(truncated, PdfReportUtils.optimizeImageForPdf(truncated, "corrupt.png"));
        }

        @Test
        void corruptLargePng_fallsBackToPlaceholderInsteadOfRawBytes() throws IOException {
            byte[] truncated = truncatedPng();
            byte[] largeCorruptPng = new byte[600_000];
            System.arraycopy(truncated, 0, largeCorruptPng, 0, truncated.length);
            assertArrayEquals(Base64.getDecoder().decode(EMPTY_PNG_BASE64),
                    PdfReportUtils.optimizeImageForPdf(largeCorruptPng, "screenshot.png"));
        }
    }

    @Nested
    class SendReport {

        private WorkOrderSendReportDTO dto(Long... customerIds) {
            WorkOrderSendReportDTO dto = new WorkOrderSendReportDTO();
            dto.setMessage("Please <b>sign</b>\nthanks");
            for (Long customerId : customerIds) dto.getCustomers().add(id(customerId));
            return dto;
        }

        private void stubRendering(WorkOrder wo) {
            when(workOrderService.findById(1L)).thenReturn(Optional.of(wo));
            when(storageServiceFactory.getStorageService()).thenReturn(storageService);
            when(mailServiceFactory.getMailService()).thenReturn(mailService);
            lenient().when(userService.findById(anyLong())).thenReturn(Optional.of(user));
            lenient().when(thymeleafTemplateEngine.process(eq("work-order-report.html"), any(Context.class)))
                    .thenReturn("<html><body><p>report</p></body></html>");
            lenient().when(brandingService.getMailBackgroundColor()).thenReturn("#5569ff");
        }

        private String[] sentTo(ArgumentCaptor<Map<String, Object>> variables,
                                ArgumentCaptor<List<EmailAttachmentDTO>> attachments) {
            ArgumentCaptor<String[]> to = ArgumentCaptor.forClass(String[].class);
            verify(mailService).sendMessageUsingThymeleafTemplate(to.capture(), anyString(), variables.capture(),
                    eq("work-order-report-email.html"), any(Locale.class), attachments.capture());
            return to.getValue();
        }

        @Test
        void notFound_throwsNotFound() {
            when(workOrderService.findById(1L)).thenReturn(Optional.empty());
            CustomException ex = assertThrows(CustomException.class, () -> service.sendReport(1L, dto(1L), user));
            assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
        }

        @Test
        void noPermission_throwsForbidden() {
            when(workOrderService.findById(1L)).thenReturn(Optional.of(buildWorkOrder(1L)));
            role.getViewPermissions().remove(PermissionEntity.WORK_ORDERS);
            CustomException ex = assertThrows(CustomException.class, () -> service.sendReport(1L, dto(1L), user));
            assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        }

        @Test
        void noViewOtherAndNotCreatorOrAssigned_throwsForbidden() {
            WorkOrder wo = buildWorkOrder(1L);
            wo.setCreatedBy(99L);
            wo.setPrimaryUser(buildUser(99L));
            when(workOrderService.findById(1L)).thenReturn(Optional.of(wo));
            role.getViewOtherPermissions().remove(PermissionEntity.WORK_ORDERS);
            CustomException ex = assertThrows(CustomException.class, () -> service.sendReport(1L, dto(1L), user));
            assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        }

        @Test
        void emailDisabled_throwsBadRequestAndSendsNothing() {
            ReflectionTestUtils.setField(service, "mailEnabled", false);
            when(workOrderService.findById(1L)).thenReturn(Optional.of(buildWorkOrder(1L)));

            CustomException ex = assertThrows(CustomException.class, () -> service.sendReport(1L, dto(), user));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getHttpStatus());
            verifyNoInteractions(mailServiceFactory);
        }

        @Test
        void noCustomers_sendsOnlyToSender() {
            stubRendering(buildWorkOrder(1L));
            ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
            ArgumentCaptor<List<EmailAttachmentDTO>> attachments = ArgumentCaptor.forClass(List.class);

            service.sendReport(1L, dto(), user);

            assertArrayEquals(new String[]{"john@test.com"}, sentTo(variables, attachments));
            verifyNoInteractions(customerService);
            EmailAttachmentDTO attachment = attachments.getValue().get(0);
            assertEquals("Work Order Report.pdf", attachment.getAttachmentName());
            assertEquals("application/pdf", attachment.getAttachmentType());
            assertTrue(new String(attachment.getAttachmentData(), 0, 5).startsWith("%PDF"));
        }

        @Test
        void customers_lookedUpInSenderCompany_withSenderCopy() {
            stubRendering(buildWorkOrder(1L));
            when(customerService.findByCompanyAndIdIn(1L, List.of(5L, 6L))).thenReturn(List.of(
                    buildCustomer(5L, "five@test.com"), buildCustomer(6L, " ")));
            ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
            ArgumentCaptor<List<EmailAttachmentDTO>> attachments = ArgumentCaptor.forClass(List.class);

            service.sendReport(1L, dto(5L, 6L), user);

            assertArrayEquals(new String[]{"five@test.com", "john@test.com"}, sentTo(variables, attachments));
        }

        @Test
        void customersWithoutEmail_throwsBadRequest() {
            when(workOrderService.findById(1L)).thenReturn(Optional.of(buildWorkOrder(1L)));
            when(customerService.findByCompanyAndIdIn(1L, List.of(5L))).thenReturn(List.of(buildCustomer(5L, null)));

            CustomException ex = assertThrows(CustomException.class, () -> service.sendReport(1L, dto(5L), user));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getHttpStatus());
            verifyNoInteractions(mailServiceFactory);
        }

        @Test
        void customMessageAndTitle_areHtmlEscapedInBody() {
            WorkOrder wo = buildWorkOrder(1L);
            wo.setTitle("Pump <script>");
            stubRendering(wo);
            ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
            ArgumentCaptor<List<EmailAttachmentDTO>> attachments = ArgumentCaptor.forClass(List.class);

            service.sendReport(1L, dto(), user);
            sentTo(variables, attachments);

            String body = (String) variables.getValue().get("messageBody");
            assertTrue(body.startsWith("John Doe shared:"), body);
            assertTrue(body.contains("Please &lt;b&gt;sign&lt;/b&gt;<br>thanks"), body);
            assertTrue(body.contains("Pump &lt;script&gt;"), body);
            assertFalse(body.contains("<script>"), body);
        }
    }

    @Nested
    class GenerateReportNotFoundAndDenied {

        @Test
        void notFound_throwsNotFound() {
            when(workOrderService.findById(1L)).thenReturn(Optional.empty());
            CustomException ex = assertThrows(CustomException.class,
                    () -> service.generateReport(1L, user, new ReportConfig()));
            assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
        }

        @Test
        void noPermission_throwsForbidden() {
            when(workOrderService.findById(1L)).thenReturn(Optional.of(buildWorkOrder(1L)));
            role.getViewPermissions().remove(PermissionEntity.WORK_ORDERS);
            CustomException ex = assertThrows(CustomException.class,
                    () -> service.generateReport(1L, user, new ReportConfig()));
            assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        }

        @Test
        void noViewOtherAndNotCreatorOrAssigned_throwsForbidden() {
            WorkOrder wo = buildWorkOrder(1L);
            wo.setCreatedBy(99L);
            wo.setPrimaryUser(buildUser(99L));
            when(workOrderService.findById(1L)).thenReturn(Optional.of(wo));
            role.getViewOtherPermissions().remove(PermissionEntity.WORK_ORDERS);
            CustomException ex = assertThrows(CustomException.class,
                    () -> service.generateReport(1L, user, new ReportConfig()));
            assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        }
    }
}
