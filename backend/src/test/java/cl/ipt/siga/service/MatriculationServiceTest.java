package cl.ipt.siga.service;

import cl.ipt.siga.dto.MatriculationResponse;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.EnrollmentRepository;
import cl.ipt.siga.repository.MatriculationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MatriculationServiceTest {

    @Mock MatriculationRepository matriculationRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock StudentService studentService;
    @Mock AcademicPeriodService periodService;
    @InjectMocks MatriculationService service;

    private AcademicPeriod period;
    private Student student;
    private Matriculation matriculation;

    @BeforeEach
    void setUp() {
        period = period(1, PeriodStatus.OPEN);
        student = student(1, plan(1, career(1, CareerStatus.ACTIVE), StudyPlanStatus.CURRENT), StudentStatus.REGULAR);
        matriculation = new Matriculation();
        matriculation.setId(1L);
        matriculation.setStudent(student);
        matriculation.setPeriod(period);
        matriculation.setRegisteredAt(LocalDate.of(2027, 3, 1));
        when(periodService.getPeriod(1L)).thenReturn(period);
        when(studentService.getStudent(1L)).thenReturn(student);
        when(matriculationRepository.save(any(Matriculation.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void findByPeriod_returnsItsMatriculations() {
        when(matriculationRepository.findByPeriodId(1L)).thenReturn(List.of(matriculation));

        assertThat(service.findByPeriod(1L)).extracting(MatriculationResponse::periodCode).containsExactly("2027-1");
    }

    @Test
    void create_inOpenPeriod_registersIt() {
        MatriculationResponse response = service.create(1L, 1L);

        assertThat(response.studentId()).isEqualTo(1L);
        assertThat(response.registeredAt()).isEqualTo(LocalDate.now());
    }

    @Test
    void create_inClosedPeriod_throwsConflict() {
        period.setStatus(PeriodStatus.CLOSED);

        assertThatThrownBy(() -> service.create(1L, 1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_alreadyMatriculated_throwsConflict() {
        when(matriculationRepository.existsByStudentIdAndPeriodId(1L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(1L, 1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_withoutEnrollments_deletesIt() {
        when(matriculationRepository.findById(1L)).thenReturn(Optional.of(matriculation));

        service.delete(1L);

        verify(matriculationRepository).delete(matriculation);
    }

    @Test
    void delete_withEnrollmentsInThePeriod_throwsConflict() {
        when(matriculationRepository.findById(1L)).thenReturn(Optional.of(matriculation));
        when(enrollmentRepository.findByStudentIdAndSectionPeriodId(1L, 1L)).thenReturn(List.of(new Enrollment()));

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_unknownMatriculation_throwsNotFound() {
        assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(NotFoundException.class);
    }
}
