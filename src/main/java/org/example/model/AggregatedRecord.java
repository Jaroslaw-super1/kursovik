package org.example.model;

import java.time.ZonedDateTime;
import java.util.Map;

public record AggregatedRecord(
        String source,
        ZonedDateTime fetchedAt,
        Map<String, Object> fields
) {}
