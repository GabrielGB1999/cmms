package com.grash.service;

import com.grash.dto.ReadingHistogramDTO;
import com.grash.model.Company;
import com.grash.model.CompanySettings;
import com.grash.model.GeneralPreferences;
import com.grash.model.Reading;
import com.grash.mapper.ReadingMapper;
import com.grash.repository.ReadingRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReadingServiceTest {

    @Test
    void nextReadingDateUsesTheCompanysCalendarDay() {
        // 23:30 UTC on 1 March is already 2 March in Tokyo and still 1 March in New York.
        Date last = Date.from(Instant.parse("2026-03-01T23:30:00Z"));
        assertEquals(LocalDate.of(2026, 3, 3),
                ReadingService.nextReadingDate(last, 1, ZoneId.of("Asia/Tokyo")));
        assertEquals(LocalDate.of(2026, 3, 2),
                ReadingService.nextReadingDate(last, 1, ZoneId.of("America/New_York")));
    }

    @Test
    void timeZoneOfFallsBackToSystemDefaultWhenInvalid() {
        Company company = new Company();
        CompanySettings settings = new CompanySettings();
        GeneralPreferences preferences = new GeneralPreferences();
        settings.setGeneralPreferences(preferences);
        company.setCompanySettings(settings);
        preferences.setTimeZone("Europe/Paris");
        assertEquals(ZoneId.of("Europe/Paris"), ReadingService.timeZoneOf(company));
        preferences.setTimeZone("MY_RANDOM_ZONE");
        assertEquals(ZoneId.systemDefault(), ReadingService.timeZoneOf(company));
    }

    private static Reading reading(String instant, double value) {
        Reading reading = new Reading();
        reading.setCreatedAt(Date.from(Instant.parse(instant)));
        reading.setValue(value);
        return reading;
    }

    @Test
    void histogramBucketsByDayInTheCompanysTimeZone() {
        ReadingRepository repository = mock(ReadingRepository.class);
        ReadingService service = new ReadingService(repository, mock(ReadingMapper.class), mock(LicenseService.class));
        // Both readings fall on 2 March in Tokyo but on different UTC days.
        when(repository.findByMeter_IdAndCreatedAtBetween(eq(1L), any(), any())).thenReturn(List.of(
                reading("2026-03-01T16:00:00Z", 10), reading("2026-03-02T05:00:00Z", 20.5)));
        Date start = Date.from(Instant.parse("2026-02-28T15:00:00Z"));
        Date end = Date.from(Instant.parse("2026-03-04T15:00:00Z"));

        List<ReadingHistogramDTO> tokyo = service.getHistogramData(1L, start, end, ZoneId.of("Asia/Tokyo"));
        assertEquals(1, tokyo.size());
        assertEquals(15.25, tokyo.get(0).getValue());
        assertEquals(2, tokyo.get(0).getCount());

        assertEquals(2, service.getHistogramData(1L, start, end, ZoneId.of("UTC")).size());
    }

    @Test
    void longRangesAreCappedAtThirtyPoints() {
        ReadingRepository repository = mock(ReadingRepository.class);
        ReadingService service = new ReadingService(repository, mock(ReadingMapper.class), mock(LicenseService.class));
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        List<Reading> daily = new java.util.ArrayList<>();
        for (int day = 0; day < 365; day++) daily.add(reading(start.plusSeconds(86400L * day + 3600).toString(), day));
        when(repository.findByMeter_IdAndCreatedAtBetween(eq(1L), any(), any())).thenReturn(daily);

        List<ReadingHistogramDTO> points = service.getHistogramData(1L, Date.from(start),
                Date.from(start.plusSeconds(86400L * 365 - 1)), ZoneId.of("UTC"));
        assertEquals(29, points.size(), "365 days in ceil(365/30) = 13-day buckets");
        assertEquals(365, points.stream().mapToInt(ReadingHistogramDTO::getCount).sum());
    }
}
