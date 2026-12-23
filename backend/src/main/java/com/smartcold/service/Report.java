package com.smartcold.service;

import java.util.List;

/** A table with a title. The same object becomes JSON, CSV or PDF. */
public record Report(String type, String title, String period, List<String> columns, List<List<Object>> rows,
                     List<String> notes) {
}
