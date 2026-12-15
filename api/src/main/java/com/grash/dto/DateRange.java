package com.grash.dto;

import com.grash.advancedsearch.FilterField;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.Date;
import java.util.List;

@SuperBuilder
@Data
@NoArgsConstructor
public class DateRange {
    private Date start;
    private Date end;
    // optional, same filter fields as the work order list search
    private List<FilterField> filterFields;
}
