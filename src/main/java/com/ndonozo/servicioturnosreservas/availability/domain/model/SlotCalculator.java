package com.ndonozo.servicioturnosreservas.availability.domain.model;

import com.ndonozo.servicioturnosreservas.professional.domain.model.WeeklySchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

public final class SlotCalculator {
    private SlotCalculator() {}

    public static List<AvailabilitySlot> freeSlots(List<WeeklySchedule> schedules, Collection<Occupancy> occupancies,
                                                   LocalDate from, LocalDate to, LocalDateTime now) {
        Set<LocalDateTime> taken = occupancies.stream() // recorre las ocupaciones una por una
                .map(occupancy -> occupancy.date().atTime(occupancy.startTime())) // Transforma la ocupacion en un solo valor
                .collect(Collectors.toSet()); // los junta en un set
        // Se indexa por el inicio: dos horarios que generan el mismo turno lo ofrecen una sola vez y el orden es el cronológico.
        Map<LocalDateTime, AvailabilitySlot> free = new TreeMap<>();   // mapa de turnos libres
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) { // primer for avanza dia por dia
            for (WeeklySchedule schedule : schedules) {                 // va probando cada dia de la plantilla contra ese dia
                if (schedule.isEnabled() && schedule.getDayOfWeek() == date.getDayOfWeek()) { // comparamos si el dia de la semana coincide con la fecha
                    addSlots(free, schedule, date, taken, now);
                }
            }
        }
        return List.copyOf(free.values());
    }


    private static void addSlots(Map<LocalDateTime, AvailabilitySlot> free, WeeklySchedule schedule, LocalDate date,
                                 Set<LocalDateTime> taken, LocalDateTime now) {
        int minutes = schedule.getSlotDurationMinutes();
        if (minutes <= 0) {
            return;
        }
        LocalTime start = schedule.getStartTime();
        while (true) {
            LocalTime end = start.plusMinutes(minutes);
            // Si sumar la duración pasa la medianoche, end queda antes que start y el turno no entra en el día.
            if (!end.isAfter(start) || end.isAfter(schedule.getEndTime())) {
                return;
            }
            LocalDateTime startAt = date.atTime(start);
            if (startAt.isAfter(now) && !taken.contains(startAt)) {
                free.putIfAbsent(startAt, new AvailabilitySlot(date, start, end));
            }
            start = end;
        }
    }
}