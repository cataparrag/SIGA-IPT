package cl.ipt.siga.service;

import cl.ipt.siga.dto.PeriodClosingResponse;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.AcademicRecordRepository;
import cl.ipt.siga.repository.EnrollmentRepository;
import cl.ipt.siga.repository.SubjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PeriodClosingServiceTest {

    @Mock EnrollmentRepository enrollmentRepository;
    @Mock AcademicRecordRepository academicRecordRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock AcademicPeriodService periodService;
    @InjectMocks PeriodClosingService service;

    private AcademicPeriod period;
    private Student student;
    private Subject tap101;
    private Subject tap102;
    private Section section101;
    private Section section102;

    @BeforeEach
    void setUp() {
        StudyPlan plan = plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
        period = period(1, PeriodStatus.OPEN);
        student = student(1, plan, StudentStatus.REGULAR);
        tap101 = subject(1, plan, "TAP101", 1);
        tap102 = subject(2, plan, "TAP102", 1);
        Teacher teacher = teacher(1, TeacherStatus.ACTIVE);
        section101 = section(1, tap101, period, teacher, 30, "L1", "M1");
        section102 = section(2, tap102, period, teacher, 30, "L2", "M2");
        when(periodService.getPeriod(1L)).thenReturn(period);
        when(subjectRepository.findByStudyPlanIdOrderBySemesterAscCodeAsc(1L)).thenReturn(List.of(tap101, tap102));
    }

    @Test
    void close_allGraded_createsRecordsAndClosesThePeriod() {
        when(enrollmentRepository.findBySectionPeriodId(1L)).thenReturn(List.of(
                enrollment(1, student, section101, 5.0), enrollment(2, student, section102, 3.5)));
        when(academicRecordRepository.countByStudentIdAndSubjectIdAndResult(1L, 2L, EnrollmentResult.FAILED)).thenReturn(1L);

        PeriodClosingResponse response = service.close(1L);

        ArgumentCaptor<AcademicRecord> records = ArgumentCaptor.forClass(AcademicRecord.class);
        verify(academicRecordRepository, times(2)).save(records.capture());
        assertThat(records.getAllValues()).extracting(AcademicRecord::getSubjectCode).containsExactly("TAP101", "TAP102");
        assertThat(records.getAllValues().get(0).getPeriodCode()).isEqualTo("2027-1");
        assertThat(response.recordsCreated()).isEqualTo(2);
        assertThat(response.status()).isEqualTo(PeriodStatus.CLOSED);
        assertThat(period.getStatus()).isEqualTo(PeriodStatus.CLOSED);
        assertThat(student.getStatus()).isEqualTo(StudentStatus.REGULAR);
    }

    @Test
    void close_secondFailureOfTheSameSubject_eliminatesTheStudent() {
        when(enrollmentRepository.findBySectionPeriodId(1L)).thenReturn(List.of(enrollment(1, student, section101, 2.0)));
        when(academicRecordRepository.countByStudentIdAndSubjectIdAndResult(1L, 1L, EnrollmentResult.FAILED)).thenReturn(2L);

        PeriodClosingResponse response = service.close(1L);

        assertThat(student.getStatus()).isEqualTo(StudentStatus.ELIMINATED);
        assertThat(response.eliminatedStudents()).containsExactly(student.getRun());
    }

    @Test
    void close_allPlanSubjectsApproved_graduatesTheStudent() {
        when(enrollmentRepository.findBySectionPeriodId(1L)).thenReturn(List.of(enrollment(1, student, section102, 6.0)));
        when(academicRecordRepository.findByStudentIdAndResult(1L, EnrollmentResult.APPROVED)).thenReturn(List.of(
                record(1, student, tap101, "2026-2", EnrollmentResult.APPROVED),
                record(2, student, tap102, "2027-1", EnrollmentResult.APPROVED)));

        PeriodClosingResponse response = service.close(1L);

        assertThat(student.getStatus()).isEqualTo(StudentStatus.GRADUATED);
        assertThat(response.graduatedStudents()).containsExactly(student.getRun());
    }

    @Test
    void close_planWithoutSubjects_doesNotGraduate() {
        when(subjectRepository.findByStudyPlanIdOrderBySemesterAscCodeAsc(1L)).thenReturn(List.of());
        when(enrollmentRepository.findBySectionPeriodId(1L)).thenReturn(List.of(enrollment(1, student, section101, 6.0)));

        service.close(1L);

        assertThat(student.getStatus()).isEqualTo(StudentStatus.REGULAR);
    }

    @Test
    void close_withPendingGrades_throwsConflictListingTheSections() {
        when(enrollmentRepository.findBySectionPeriodIdAndFinalGradeIsNull(1L)).thenReturn(List.of(
                enrollment(1, student, section101, null), enrollment(2, student, section102, null)));

        assertThatThrownBy(() -> service.close(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("TAP101 (1 sin nota)")
                .hasMessageContaining("TAP102");
        verify(academicRecordRepository, never()).save(any());
        assertThat(period.getStatus()).isEqualTo(PeriodStatus.OPEN);
    }

    @Test
    void close_alreadyClosedPeriod_throwsConflict() {
        period.setStatus(PeriodStatus.CLOSED);

        assertThatThrownBy(() -> service.close(1L)).isInstanceOf(ConflictException.class);
    }
}
