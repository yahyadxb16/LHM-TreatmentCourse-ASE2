package lhmmanagetreatment;

import java.time.LocalDate;
import java.math.BigDecimal;
public record TreatmentCourseSummary(String courseId, CourseStatus status, LocalDate expectedEnd,
                                     LocalDate actualEnd, BigDecimal finalCost, long version) { }
