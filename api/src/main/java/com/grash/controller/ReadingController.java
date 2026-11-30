package com.grash.controller;

import com.grash.dto.DateRange;
import com.grash.dto.ReadingHistogramDTO;
import com.grash.dto.ReadingPatchDTO;
import com.grash.dto.SuccessResponse;
import com.grash.exception.CustomException;
import com.grash.model.*;
import com.grash.model.enums.NotificationType;
import com.grash.model.enums.PlanFeatures;
import com.grash.model.enums.WorkOrderMeterTriggerCondition;
import com.grash.service.*;
import com.grash.utils.Helper;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/readings")
@Tag(name = "reading")
@RequiredArgsConstructor
public class ReadingController {

    private final MeterService meterService;
    private final ReadingService readingService;
    private final UserService userService;
    private final WorkOrderMeterTriggerService workOrderMeterTriggerService;
    private final NotificationService notificationService;
    private final WorkOrderService workOrderService;
    private final MessageSource messageSource;


    @GetMapping("/meter/{id}")
    @PreAuthorize("permitAll()")

    public Collection<Reading> getByMeter(@PathVariable("id") Long id, HttpServletRequest req) {
        OwnUser user = userService.whoami(req);
        Optional<Meter> optionalMeter = meterService.findById(id);
        if (optionalMeter.isPresent()) {
            if (!optionalMeter.get().canBeViewedBy(user))
                throw new CustomException("Access denied", HttpStatus.FORBIDDEN);
            return readingService.findByMeter(id);
        } else throw new CustomException("Not found", HttpStatus.NOT_FOUND);
    }

    @PostMapping("/meter/{id}/histogram")
    @PreAuthorize("permitAll()")
    public List<ReadingHistogramDTO> getHistogram(@PathVariable("id") Long id, @RequestBody DateRange dateRange,
                                                  HttpServletRequest req) {
        OwnUser user = userService.whoami(req);
        Meter meter = meterService.findById(id)
                .orElseThrow(() -> new CustomException("Meter not found", HttpStatus.NOT_FOUND));
        if (!meter.canBeViewedBy(user))
            throw new CustomException("Access denied", HttpStatus.FORBIDDEN);
        if (dateRange.getStart() == null || dateRange.getEnd() == null)
            throw new CustomException("Start and end dates are required", HttpStatus.BAD_REQUEST);
        if (dateRange.getStart().after(dateRange.getEnd()))
            throw new CustomException("Start date must be before end date", HttpStatus.BAD_REQUEST);
        return readingService.getHistogramData(id, dateRange.getStart(), dateRange.getEnd(),
                ReadingService.timeZoneOf(meter.getCompany()));
    }

    @PostMapping("")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    Reading create(@Valid @RequestBody Reading readingReq, HttpServletRequest req) {
        OwnUser user = userService.whoami(req);
        if (!user.getCompany().getSubscription().getSubscriptionPlan().getFeatures().contains(PlanFeatures.METER))
            throw new CustomException("Access denied", HttpStatus.FORBIDDEN);
        Optional<Meter> optionalMeter = meterService.findById(readingReq.getMeter().getId());
        if (optionalMeter.isPresent()) {
            Meter meter = optionalMeter.get();
            if (!meter.canBeViewedBy(user))
                throw new CustomException("Access denied", HttpStatus.FORBIDDEN);
            Optional<Reading> optionalLastReading = readingService.findLastByMeter(meter.getId());
            if (optionalLastReading.isPresent()) {
                ZoneId zone = ReadingService.timeZoneOf(meter.getCompany());
                LocalDate nextReading = ReadingService.nextReadingDate(optionalLastReading.get().getCreatedAt(),
                        meter.getUpdateFrequency(), zone);
                if (LocalDate.now(zone).isBefore(nextReading)) {
                    throw new CustomException("The update frequency has not been respected", HttpStatus.NOT_ACCEPTABLE);
                }
            }
            Collection<WorkOrderMeterTrigger> meterTriggers = workOrderMeterTriggerService.findByMeter(meter.getId());
            Locale locale = Helper.getLocale(user);
            meterTriggers.forEach(meterTrigger -> {
                boolean error = false;
                StringBuilder message = new StringBuilder();
                String title = messageSource.getMessage("new_wo", null, locale);
                Object[] notificationArgs = new Object[]{meter.getName(), meterTrigger.getValue(), meter.getUnit()};
                if (meterTrigger.getTriggerCondition().equals(WorkOrderMeterTriggerCondition.LESS_THAN)) {
                    if (readingReq.getValue() < meterTrigger.getValue()) {
                        error = true;
                        message.append(messageSource.getMessage("notification_reading_less_than", notificationArgs,
                                locale));
                    }
                } else if (readingReq.getValue() > meterTrigger.getValue()) {
                    error = true;
                    message.append(messageSource.getMessage("notification_reading_more_than", notificationArgs,
                            locale));
                }
                if (error) {
                    notificationService.createMultiple(meter.getUsers().stream().map(user1 ->
                            new Notification(message.toString(), user1, NotificationType.METER, meter.getId())
                    ).collect(Collectors.toList()), true, title);
                    WorkOrder workOrder = workOrderService.getWorkOrderFromWorkOrderBase(meterTrigger);
                    workOrderService.create(workOrder, user.getCompany());
                }
            });
            return readingService.create(readingReq);
        } else throw new CustomException("Not found", HttpStatus.NOT_FOUND);
    }

    /**
     * Corrects a reading's value. Meter triggers are deliberately not re-evaluated: a trigger fires once,
     * when a reading is taken, and re-running it on every correction would raise duplicate work orders.
     */
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ROLE_CLIENT')")

    public Reading patch(@Valid @RequestBody ReadingPatchDTO reading,
                         @PathVariable("id") Long id,
                         HttpServletRequest req) {
        OwnUser user = userService.whoami(req);
        Optional<Reading> optionalReading = readingService.findById(id).filter(r -> r.getMeter().getCompany().getId().equals(user.getCompany().getId()));

        if (optionalReading.isPresent()) {
            if (reading.getValue() == null)
                throw new CustomException("Reading value is required", HttpStatus.BAD_REQUEST);
            if (!optionalReading.get().getMeter().canBeEditedBy(user))
                throw new CustomException("Forbidden", HttpStatus.FORBIDDEN);
            return readingService.update(id, reading);
        } else throw new CustomException("Reading not found", HttpStatus.NOT_FOUND);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ROLE_CLIENT')")

    public ResponseEntity<SuccessResponse> delete(@PathVariable("id") Long id, HttpServletRequest req) {
        OwnUser user = userService.whoami(req);

        Optional<Reading> optionalReading = readingService.findById(id).filter(r -> r.getMeter().getCompany().getId().equals(user.getCompany().getId()));
        if (optionalReading.isPresent()) {
            if (!optionalReading.get().getMeter().canBeEditedBy(user))
                throw new CustomException("Forbidden", HttpStatus.FORBIDDEN);
            readingService.delete(id);
            return new ResponseEntity<>(new SuccessResponse(true, "Deleted successfully"),
                    HttpStatus.OK);
        } else throw new CustomException("Reading not found", HttpStatus.NOT_FOUND);
    }
}


