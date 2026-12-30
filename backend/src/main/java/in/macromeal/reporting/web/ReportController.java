package in.macromeal.reporting.web;

import in.macromeal.ordering.api.OrderingApi.Sales;
import in.macromeal.reporting.service.ReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
class ReportController {

    private final ReportService reports;

    ReportController(ReportService reports) { this.reports = reports; }

    @GetMapping("/admin/reports/sales")
    Sales sales(@RequestParam LocalDate from, @RequestParam LocalDate to) { return reports.sales(from, to); }

    @GetMapping("/admin/reports/margins")
    List<ReportService.Margin> margins() { return reports.margins(); }

    /** Under /kitchen so that staff can open it. */
    @GetMapping("/kitchen/prep")
    ReportService.PrepList prep(@RequestParam LocalDate date) { return reports.prep(date); }
}
