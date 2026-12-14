package cl.ipt.siga.service;

import cl.ipt.siga.dto.TeacherRequest;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.PeriodStatus;
import cl.ipt.siga.model.Teacher;
import cl.ipt.siga.model.TeacherStatus;
import cl.ipt.siga.repository.SectionRepository;
import cl.ipt.siga.repository.TeacherRepository;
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

import static cl.ipt.siga.service.TestData.teacher;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TeacherServiceTest {

    @Mock TeacherRepository teacherRepository;
    @Mock SectionRepository sectionRepository;
    @InjectMocks TeacherService service;

    private final TeacherRequest request =
            new TeacherRequest("11111111-1", "Ana Rojas", "ana@ipt.cl", "Ingeniera", "Magíster");
    private Teacher teacher;

    @BeforeEach
    void setUp() {
        teacher = teacher(1, TeacherStatus.ACTIVE);
        when(teacherRepository.findById(1L)).thenReturn(Optional.of(teacher));
        when(teacherRepository.save(any(Teacher.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void findAll_and_findById_returnTeachers() {
        when(teacherRepository.findAll()).thenReturn(List.of(teacher));

        assertThat(service.findAll()).hasSize(1);
        assertThat(service.findById(1L).fullName()).isEqualTo("Docente 1");
    }

    @Test
    void findById_unknownTeacher_throwsNotFound() {
        assertThatThrownBy(() -> service.findById(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_newTeacher_startsActive() {
        assertThat(service.create(request).status()).isEqualTo(TeacherStatus.ACTIVE);
    }

    @Test
    void create_duplicatedRunOrEmail_throwsConflict() {
        when(teacherRepository.existsByRun("11111111-1")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ConflictException.class);

        when(teacherRepository.existsByRun("11111111-1")).thenReturn(false);
        when(teacherRepository.existsByEmail("ana@ipt.cl")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ConflictException.class);
    }

    @Test
    void update_changesTheFields() {
        assertThat(service.update(1L, request).email()).isEqualTo("ana@ipt.cl");
    }

    @Test
    void update_duplicatedRunOrEmail_throwsConflict() {
        when(teacherRepository.existsByRunAndIdNot("11111111-1", 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, request)).isInstanceOf(ConflictException.class);

        when(teacherRepository.existsByRunAndIdNot("11111111-1", 1L)).thenReturn(false);
        when(teacherRepository.existsByEmailAndIdNot("ana@ipt.cl", 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, request)).isInstanceOf(ConflictException.class);
    }

    @Test
    void changeStatus_toInactiveWithoutOpenSections_isAllowed() {
        assertThat(service.changeStatus(1L, TeacherStatus.INACTIVE).status()).isEqualTo(TeacherStatus.INACTIVE);
    }

    @Test
    void changeStatus_toInactiveWithSectionsInOpenPeriod_throwsConflict() {
        when(sectionRepository.existsByTeacherIdAndPeriodStatus(1L, PeriodStatus.OPEN)).thenReturn(true);

        assertThatThrownBy(() -> service.changeStatus(1L, TeacherStatus.INACTIVE)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_withoutSections_deletesIt() {
        service.delete(1L);

        verify(teacherRepository).delete(teacher);
    }

    @Test
    void delete_withSections_throwsConflict() {
        when(sectionRepository.existsByTeacherId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }
}
