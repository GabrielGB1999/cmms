package com.grash.mapper;

import com.grash.dto.FileShowDTO;
import com.grash.dto.MeterMiniDTO;
import com.grash.dto.MeterPatchDTO;
import com.grash.dto.MeterShowDTO;
import com.grash.model.Meter;
import com.grash.service.ReadingService;
import org.mapstruct.AfterMapping;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

import java.time.ZoneId;
import java.util.Date;

@Mapper(componentModel = "spring", uses = {LocationMapper.class, AssetMapper.class, UserMapper.class, FileMapper.class})
public interface MeterMapper {
    Meter updateMeter(@MappingTarget Meter entity, MeterPatchDTO dto);

    MeterPatchDTO toPatchDto(Meter model);

    MeterShowDTO toShowDto(Meter model, @Context ReadingService readingService);

    @AfterMapping
    default MeterShowDTO toShowDto(Meter model, @MappingTarget MeterShowDTO target,
                                   @Context ReadingService readingService) {
        readingService.findLastByMeter(target.getId()).ifPresent(lastReading -> {
            target.setLastReading(lastReading.getCreatedAt());
            ZoneId zone = ReadingService.timeZoneOf(model.getCompany());
            target.setNextReading(Date.from(ReadingService.nextReadingDate(lastReading.getCreatedAt(),
                    target.getUpdateFrequency(), zone).atStartOfDay(zone).toInstant()));
        });
        return target;
    }

    MeterMiniDTO toMiniDto(Meter model);
}
