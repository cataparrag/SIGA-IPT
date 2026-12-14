package cl.ipt.siga.service;

import cl.ipt.siga.dto.EnrollmentResponse;
import cl.ipt.siga.exception.BadRequestException;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.ForbiddenException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.EnrollmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GradeServiceTest {

    @Mock EnrollmentRepository enrollmentRepository;
    @Mock EnrollmentService enrollmentService;
    @InjectMocks GradeService service;

    private AcademicPeriod period;
    private Enrollment enrollment;

    @BeforeEach
    void setUp() {
        StudyPlan plan = plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT);
        period = period(1, PeriodStatus.OPEN);
        Section section = section(1, subject(1, plan, "TAP101", 1), period, teacher(1, TeacherStatus.ACTIVE), 30, "L1", "M1");
        enrollment = enrollment(1, student(1, plan, StudentStatus.REGULAR), section, null);
        when(enrollmentService.getEnrollment(1L)).thenReturn(enrollment);
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void registerGrade_fourOrMore_isApproved() {
        EnrollmentResponse response = service.registerGrade(1L, 1L, 4.0);

        assertThat(response.finalGrade()).isEqualTo(4.0);
        assertThat(response.result()).isEqualTo(EnrollmentResult.APPROVED);
    }

    @Test
    void registerGrade_belowFour_isFailed() {
        assertThat(service.registerGrade(1L, 1L, 3.9).result()).isEqualTo(EnrollmentResult.FAILED);
    }

    @Test
    void registerGrade_again_replacesThePreviousGrade() {
        enrollment.setFinalGrade(3.0);
        enrollment.setResult(EnrollmentResult.FAILED);

        EnrollmentResponse response = service.registerGrade(1L, 1L, 6.5);

        assertThat(response.finalGrade()).isEqualTo(6.5);
        assertThat(response.result()).isEqualTo(EnrollmentResult.APPROVED);
    }

    @Test
    void registerGrade_byAnotherTeacher_throwsForbidden() {
        assertThatThrownBy(() -> service.registerGrade(1L, 2L, 5.0)).isInstanceOf(ForbiddenException.class);
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void registerGrade_inClosedPeriod_throwsConflict() {
        period.setStatus(PeriodStatus.CLOSED);

        assertThatThrownBy(() -> service.registerGrade(1L, 1L, 5.0)).isInstanceOf(ConflictException.class);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.9, 7.1, 5.55})
    void registerGrade_outOfRangeOrTooManyDecimals_throwsBadRequest(double grade) {
        assertThatThrownBy(() -> service.registerGrade(1L, 1L, grade)).isInstanceOf(BadRequestException.class);
    }
}
