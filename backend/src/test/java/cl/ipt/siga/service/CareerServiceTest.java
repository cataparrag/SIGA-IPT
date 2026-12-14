package cl.ipt.siga.service;

import cl.ipt.siga.dto.CareerRequest;
import cl.ipt.siga.dto.CareerResponse;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.Career;
import cl.ipt.siga.model.CareerStatus;
import cl.ipt.siga.repository.CareerRepository;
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

import static cl.ipt.siga.service.TestData.career;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CareerServiceTest {

    @Mock CareerRepository careerRepository;
    @Mock StudyPlanRepository studyPlanRepository;
    @Mock StudentRepository studentRepository;
    @InjectMocks CareerService service;

    private final CareerRequest request = new CareerRequest("10450", "Técnico Analista Programador", "Desarrollo");

    @BeforeEach
    void setUp() {
        when(careerRepository.save(any(Career.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void findAll_returnsEveryCareer() {
        when(careerRepository.findAll()).thenReturn(List.of(career(1, CareerStatus.ACTIVE), career(2, CareerStatus.INACTIVE)));

        assertThat(service.findAll()).extracting(CareerResponse::code).containsExactly("C1", "C2");
    }

    @Test
    void findById_existingCareer_returnsItWithFourSemesters() {
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career(1, CareerStatus.ACTIVE)));

        CareerResponse response = service.findById(1L);

        assertThat(response.code()).isEqualTo("C1");
        assertThat(response.durationSemesters()).isEqualTo(4);
    }

    @Test
    void findById_unknownCareer_throwsNotFound() {
        when(careerRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_newCareer_startsActive() {
        CareerResponse response = service.create(request);

        assertThat(response.code()).isEqualTo("10450");
        assertThat(response.status()).isEqualTo(CareerStatus.ACTIVE);
    }

    @Test
    void create_duplicatedCode_throwsConflict() {
        when(careerRepository.existsByCode("10450")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ConflictException.class);
        verify(careerRepository, never()).save(any());
    }

    @Test
    void update_changesTheFields() {
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career(1, CareerStatus.ACTIVE)));

        CareerResponse response = service.update(1L, request);

        assertThat(response.name()).isEqualTo("Técnico Analista Programador");
        assertThat(response.code()).isEqualTo("10450");
    }

    @Test
    void update_codeUsedByAnotherCareer_throwsConflict() {
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career(1, CareerStatus.ACTIVE)));
        when(careerRepository.existsByCodeAndIdNot("10450", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request)).isInstanceOf(ConflictException.class);
    }

    @Test
    void changeStatus_setsTheNewStatus() {
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career(1, CareerStatus.ACTIVE)));

        assertThat(service.changeStatus(1L, CareerStatus.INACTIVE).status()).isEqualTo(CareerStatus.INACTIVE);
    }

    @Test
    void delete_withoutPlansOrStudents_deletesIt() {
        Career career = career(1, CareerStatus.ACTIVE);
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career));

        service.delete(1L);

        verify(careerRepository).delete(career);
    }

    @Test
    void delete_withStudyPlans_throwsConflict() {
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career(1, CareerStatus.ACTIVE)));
        when(studyPlanRepository.existsByCareerId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
        verify(careerRepository, never()).delete(any());
    }

    @Test
    void delete_withStudents_throwsConflict() {
        when(careerRepository.findById(1L)).thenReturn(Optional.of(career(1, CareerStatus.ACTIVE)));
        when(studentRepository.existsByCareerId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }
}
