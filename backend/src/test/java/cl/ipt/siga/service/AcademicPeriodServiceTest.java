package cl.ipt.siga.service;

import cl.ipt.siga.dto.PeriodRequest;
import cl.ipt.siga.dto.PeriodResponse;
import cl.ipt.siga.exception.BadRequestException;
import cl.ipt.siga.exception.ConflictException;
import cl.ipt.siga.exception.NotFoundException;
import cl.ipt.siga.model.AcademicPeriod;
import cl.ipt.siga.model.PeriodStatus;
import cl.ipt.siga.repository.AcademicPeriodRepository;
import cl.ipt.siga.repository.SectionRepository;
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

import static cl.ipt.siga.service.TestData.period;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AcademicPeriodServiceTest {

    @Mock AcademicPeriodRepository periodRepository;
    @Mock SectionRepository sectionRepository;
    @InjectMocks AcademicPeriodService service;

    @BeforeEach
    void setUp() {
        when(periodRepository.save(any(AcademicPeriod.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void findAll_and_findById_returnPeriods() {
        AcademicPeriod period = period(1, PeriodStatus.OPEN);
        when(periodRepository.findAllByOrderByYearDescSemesterDesc()).thenReturn(List.of(period));
        when(periodRepository.findById(1L)).thenReturn(Optional.of(period));

        assertThat(service.findAll()).extracting(PeriodResponse::code).containsExactly("2027-1");
        assertThat(service.findById(1L).status()).isEqualTo(PeriodStatus.OPEN);
    }

    @Test
    void findById_unknownPeriod_throwsNotFound() {
        assertThatThrownBy(() -> service.findById(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_newPeriod_startsOpen() {
        PeriodResponse response = service.create(new PeriodRequest(2027, 2));

        assertThat(response.code()).isEqualTo("2027-2");
        assertThat(response.status()).isEqualTo(PeriodStatus.OPEN);
    }

    @Test
    void create_invalidSemester_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(new PeriodRequest(2027, 3))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_invalidYear_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(new PeriodRequest(1990, 1))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_existingPeriod_throwsConflict() {
        when(periodRepository.existsByYearAndSemester(2027, 1)).thenReturn(true);

        assertThatThrownBy(() -> service.create(new PeriodRequest(2027, 1))).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_withoutSections_deletesIt() {
        AcademicPeriod period = period(1, PeriodStatus.OPEN);
        when(periodRepository.findById(1L)).thenReturn(Optional.of(period));

        service.delete(1L);

        verify(periodRepository).delete(period);
    }

    @Test
    void delete_withSections_throwsConflict() {
        when(periodRepository.findById(1L)).thenReturn(Optional.of(period(1, PeriodStatus.OPEN)));
        when(sectionRepository.existsByPeriodId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ConflictException.class);
    }
}
