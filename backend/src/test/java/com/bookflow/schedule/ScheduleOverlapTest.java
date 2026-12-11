package com.bookflow.schedule;

import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.repository.EmployeeRepository;
import com.bookflow.schedule.dto.request.CreateScheduleRequest;
import com.bookflow.schedule.entity.Schedule;
import com.bookflow.schedule.entity.ScheduleDay;
import com.bookflow.schedule.entity.ScheduleStatus;
import com.bookflow.schedule.mapper.ScheduleMapper;
import com.bookflow.schedule.repository.ScheduleRepository;
import com.bookflow.schedule.service.impl.ScheduleServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Dos horarios del mismo empleado y día no pueden cruzarse. */
class ScheduleOverlapTest {

    private final ScheduleRepository repository = mock(ScheduleRepository.class);
    private final ScheduleMapper mapper = mock(ScheduleMapper.class);
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final ScheduleServiceImpl service = new ScheduleServiceImpl(repository, mapper, employees);

    @BeforeEach
    void setUp() {
        Employee employee = new Employee();
        employee.setId(5L);
        when(employees.findById(5L)).thenReturn(Optional.of(employee));
        Schedule existing = new Schedule();
        existing.setId(1L);
        existing.setStartTime(LocalTime.of(8, 0));
        existing.setEndTime(LocalTime.of(12, 0));
        when(repository.findAllByEmployeeIdAndDayOfWeekAndStatus(5L, ScheduleDay.MONDAY, ScheduleStatus.ACTIVE))
            .thenReturn(List.of(existing));
        when(mapper.toEntity(any())).thenReturn(new Schedule());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateScheduleRequest request(int from, int to) {
        CreateScheduleRequest r = new CreateScheduleRequest();
        r.setDayOfWeek(ScheduleDay.MONDAY);
        r.setStartTime(LocalTime.of(from, 0));
        r.setEndTime(LocalTime.of(to, 0));
        return r;
    }

    @Test
    void overlappingScheduleIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.create(5L, request(10, 14)));
    }

    @Test
    void splitShiftIsAllowed() {
        assertDoesNotThrow(() -> service.create(5L, request(14, 19)));
    }
}
