package cl.ipt.siga.service;

import cl.ipt.siga.dto.StudentRequest;
import cl.ipt.siga.dto.StudentResponse;
import cl.ipt.siga.exception.BadRequestException;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.*;
import cl.ipt.siga.repository.AcademicRecordRepository;
import cl.ipt.siga.repository.EnrollmentRepository;
import cl.ipt.siga.repository.StudentRepository;
import cl.ipt.siga.repository.StudyPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static cl.ipt.siga.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StudentServiceTest {

    @Mock StudentRepository studentRepository;
    @Mock StudyPlanRepository studyPlanRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock AcademicRecordRepository academicRecordRepository;
    @Mock CareerService careerService;
    @Mock StudyPlanService studyPlanService;
    @InjectMocks StudentService service;

    private final Career career = career(1, CareerStatus.ACTIVE);
    private final StudyPlan currentPlan = plan(1, career, StudyPlanStatus.CURRENT);
    private final Career otherCareer = career(2, CareerStatus.ACTIVE);
    private final StudyPlan otherCareerPlan = plan(2, otherCareer, StudyPlanStatus.CURRENT);
    private Student student;

    @BeforeEach
    void setUp() {
        student = student(1, currentPlan, StudentStatus.REGULAR);
        when(careerService.getCareer(1L)).thenReturn(career);
        when(careerService.getCareer(2L)).thenReturn(otherCareer);
        when(studyPlanRepository.findByCareerIdAndStatus(1L, StudyPlanStatus.CURRENT)).thenReturn(Optional.of(currentPlan));
        when(studyPlanRepository.findByCareerIdAndStatus(2L, StudyPlanStatus.CURRENT)).thenReturn(Optional.of(otherCareerPlan));
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static StudentRequest request(Long careerId, Long planId) {
        return new StudentRequest("21111111-1", "Pedro Soto", "pedro@ipt.cl", careerId, planId);
    }

    @Test
    void findAll_and_findById_returnStudents() {
        when(studentRepository.findAll()).thenReturn(List.of(student));

        assertThat(service.findAll()).hasSize(1);
        assertThat(service.findById(1L).careerCode()).isEqualTo("C1");
    }

    @Test
    void findById_unknownStudent_throwsNotFound() {
        assertThatThrownBy(() -> service.findById(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_assignsTheCurrentPlanAndStartsRegular() {
        StudentResponse response = service.create(request(1L, null));

        assertThat(response.studyPlanId()).isEqualTo(1L);
        assertThat(response.status()).isEqualTo(StudentStatus.REGULAR);
    }

    @Test
    void create_duplicatedRun_throwsConflict() {
        when(studentRepository.existsByRun("21111111-1")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(1L, null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_duplicatedEmail_throwsConflict() {
        when(studentRepository.existsByEmail("pedro@ipt.cl")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(1L, null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_inInactiveCareer_throwsConflict() {
        career.setStatus(CareerStatus.INACTIVE);

        assertThatThrownBy(() -> service.create(request(1L, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("inactiva");
    }

    @Test
    void create_careerWithoutCurrentPlan_throwsConflict() {
        when(studyPlanRepository.findByCareerIdAndStatus(1L, StudyPlanStatus.CURRENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(1L, null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void update_sameCareer_onlyChangesPersonalData() {
        StudentResponse response = service.update(1L, request(1L, null));

        assertThat(response.fullName()).isEqualTo("Pedro Soto");
        assertThat(response.studyPlanId()).isEqualTo(1L);
    }

    @Test
    void update_newCareerWithoutActivity_movesToItsCurrentPlan() {
        StudentResponse response = service.update(1L, request(2L, null));

        assertThat(response.careerId()).isEqualTo(2L);
        assertThat(response.studyPlanId()).isEqualTo(2L);
    }

    @Test
    void update_explicitPlanOfTheCareer_usesIt() {
        StudyPlan oldPlan = plan(3, career, StudyPlanStatus.NOT_CURRENT);
        when(studyPlanService.getStudyPlan(3L)).thenReturn(oldPlan);

        assertThat(service.update(1L, request(1L, 3L)).studyPlanId()).isEqualTo(3L);
    }

    @Test
    void update_planOfAnotherCareer_throwsBadRequest() {
        when(studyPlanService.getStudyPlan(2L)).thenReturn(otherCareerPlan);

        assertThatThrownBy(() -> service.update(1L, request(1L, 2L))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void update_careerChangeWithEnrollments_throwsConflict() {
        when(enrollmentRepository.existsByStudentId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request(2L, null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void update_duplicatedRunOrEmail_throwsConflict() {
        when(studentRepository.existsByRunAndIdNot("21111111-1", 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, request(1L, null))).isInstanceOf(ConflictException.class);

        when(studentRepository.existsByRunAndIdNot("21111111-1", 1L)).thenReturn(false);
        when(studentRepository.existsByEmailAndIdNot("pedro@ipt.cl", 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, request(1L, null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void changeStatus_toPostponed_isAllowed() {
        assertThat(service.changeStatus(1L, StudentStatus.POSTPONED).status()).isEqualTo(StudentStatus.POSTPONED);
    }

    @Test
    void changeStatus_toGraduatedManually_throwsBadRequest() {
        assertThatThrownBy(() -> service.changeStatus(1L, StudentStatus.GRADUATED)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void changeStatus_ofEliminatedStudent_throwsConflict() {
        student.setStatus(StudentStatus.ELIMINATED);

        assertThatThrownBy(() -> service.changeStatus(1L, StudentStatus.REGULAR)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_withoutActivity_deletesIt() {
        service.delete(1L);

        verify(studentRepository).delete(student);
    }

    @Test
    void delete_withAcademicRecord_throwsConflict() {
        when(academicRecordRepository.existsByStudentId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }
}
