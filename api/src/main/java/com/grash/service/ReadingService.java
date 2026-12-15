package com.grash.service;

import com.grash.dto.ReadingHistogramDTO;
import com.grash.dto.ReadingPatchDTO;
import com.grash.dto.license.LicenseEntitlement;
import com.grash.exception.CustomException;
import com.grash.mapper.ReadingMapper;
import com.grash.model.Company;
import com.grash.model.OwnUser;
import com.grash.model.Reading;
import com.grash.model.enums.RoleType;
import com.grash.repository.ReadingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ReadingService {
    private final ReadingRepository readingRepository;
    private final ReadingMapper readingMapper;
    private final LicenseService licenseService;
    private MeterService meterService;

    @Autowired
    public void setDeps(@Lazy MeterService meterService
    ) {
        this.meterService = meterService;
    }

    public Reading create(Reading Reading) {
        return readingRepository.save(Reading);
    }

    public Reading update(Long id, ReadingPatchDTO reading) {
        if (readingRepository.existsById(id)) {
            Reading savedReading = readingRepository.findById(id).get();
            return readingRepository.save(readingMapper.updateReading(savedReading, reading));
        } else throw new CustomException("Not found", HttpStatus.NOT_FOUND);
    }

    public Collection<Reading> getAll() {
        return readingRepository.findAll();
    }

    public void delete(Long id) {
        readingRepository.deleteById(id);
    }

    public Optional<Reading> findById(Long id) {
        return readingRepository.findById(id);
    }

    public Collection<Reading> findByCompany(Long id) {
        return readingRepository.findByCompany_Id(id);
    }

    public Collection<Reading> findByMeter(Long id) {
        return readingRepository.findByMeter_Id(id);
    }

    public Optional<Reading> findLastByMeter(Long id) {
        return readingRepository.findFirstByMeter_IdOrderByCreatedAtDesc(id);
    }

    public static ZoneId timeZoneOf(Company company) {
        try {
            return ZoneId.of(company.getCompanySettings().getGeneralPreferences().getTimeZone());
        } catch (DateTimeException | NullPointerException e) {
            return ZoneId.systemDefault();
        }
    }

    /**
     * The calendar day, in the company's time zone, from which the next reading may be taken.
     */
    public static LocalDate nextReadingDate(Date lastReading, int updateFrequencyDays, ZoneId zone) {
        return lastReading.toInstant().atZone(zone).toLocalDate().plusDays(updateFrequencyDays);
    }

    /**
     * Averages the meter's readings between start and end into at most 30 buckets of whole days,
     * day boundaries taken in the given time zone. Empty buckets are omitted.
     */
    public List<ReadingHistogramDTO> getHistogramData(Long meterId, Date start, Date end, ZoneId zone) {
        Collection<Reading> readings = readingRepository.findByMeter_IdAndCreatedAtBetween(meterId, start, end);
        if (readings.isEmpty()) return Collections.emptyList();

        LocalDate firstDay = start.toInstant().atZone(zone).toLocalDate();
        LocalDate lastDay = end.toInstant().atZone(zone).toLocalDate();
        int maxPoints = 30;
        long bucketDays = Math.max(1, (ChronoUnit.DAYS.between(firstDay, lastDay) + maxPoints) / maxPoints);

        List<ReadingHistogramDTO> result = new ArrayList<>();
        for (LocalDate day = firstDay; !day.isAfter(lastDay); day = day.plusDays(bucketDays)) {
            long from = day.atStartOfDay(zone).toInstant().toEpochMilli();
            long to = day.plusDays(bucketDays).atStartOfDay(zone).toInstant().toEpochMilli();
            DoubleSummaryStatistics stats = readings.stream()
                    .filter(r -> r.getCreatedAt().getTime() >= from && r.getCreatedAt().getTime() < to)
                    .mapToDouble(Reading::getValue).summaryStatistics();
            if (stats.getCount() > 0) {
                result.add(ReadingHistogramDTO.builder()
                        .date(new Date((from + Math.min(to, end.getTime())) / 2))
                        .value(Math.round(stats.getAverage() * 100.0) / 100.0)
                        .count((int) stats.getCount())
                        .build());
            }
        }
        return result;
    }
}
