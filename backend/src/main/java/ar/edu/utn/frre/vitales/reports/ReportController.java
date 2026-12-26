package ar.edu.utn.frre.vitales.reports;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.security.CurrentUser;

/** RU6 and CUS "Consultar / Generar informes y estadísticas": the summary on screen and the tables to download. */
@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasAuthority('reports.read')")
public class ReportController {

    private final SummaryService summary;
    private final CsvService csv;
    private final CurrentUser current;
    private final Clock clock;

    public ReportController(SummaryService summary, CsvService csv, CurrentUser current, Clock clock) {
        this.summary = summary;
        this.csv = csv;
        this.current = current;
        this.clock = clock;
    }

    @GetMapping("/summary")
    public SummaryService.Summary summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate last = to == null ? LocalDate.now(clock) : to;
        return summary.between(from == null ? last.minusMonths(6).withDayOfMonth(1) : from, last);
    }

    @GetMapping("/{kind}")
    public ResponseEntity<byte[]> csv(@PathVariable String kind) {
        String file = kind + "-" + LocalDate.now(clock) + ".csv";
        byte[] content = csv.export(current.get(), kind).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8)).body(content);
    }
}
