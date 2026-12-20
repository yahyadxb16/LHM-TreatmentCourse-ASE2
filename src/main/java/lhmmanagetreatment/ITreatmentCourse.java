package lhmmanagetreatment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ITreatmentCourse {
    TreatmentCourse createCourse(String courseId, String clientId, String practitionerId, LocalDate start, LocalDate end);
    CostEstimate submitEstimate(String courseId, String practitionerId);
    void approveEstimate(String courseId, String clientId, String estimateId);
    void rejectEstimate(String courseId, String clientId, String estimateId);
    void updateCourse(String courseId, String practitionerId, long expectedVersion, CourseChange change);
    void decideAmendment(String courseId, String clientId, String estimateId, boolean accept);
    void cancelCourse(String courseId, String actorId, String reason);
    void restartCourse(String courseId, String practitionerId, String consentingClientId, String eventId);
    void completeCourse(String courseId, String practitionerId, BigDecimal cost, LocalDate date);
    List<TreatmentCourseSummary> listCourses(String managerId, CourseStatus filter);
}
