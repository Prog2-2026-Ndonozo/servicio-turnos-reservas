package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.mapper;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.*;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto.*;
import org.springframework.stereotype.Component;

@Component
public class ReservationDtoMapper {

    public CreateReservationCommand toCommand(long userId, CreateReservationRequest request) {
        return new CreateReservationCommand(userId, request.professionalId(), request.date(), request.startTime());
    }

    public ConfirmReservationCommand toCommand(long userId, String reservationProcessId, ConfirmReservationRequest request) {
        return new ConfirmReservationCommand(userId, reservationProcessId, request.firstName().strip(), request.lastName().strip());
    }

    public SubmitPhoneCommand toCommand(long userId, String reservationProcessId, SubmitPhoneRequest request) {
        return new SubmitPhoneCommand(userId, reservationProcessId, request.phoneNumber().strip());
    }

    // El holdId no sale: es un identificador interno de la cátedra (ADR-0008).
    public ReservationResponse toResponse(ReservationProcess process) {
        return new ReservationResponse(process.reservationProcessId(), process.status().name(), process.expiresAt());
    }

    public ReservationStatusQuery toStatusQuery(long userId, String reservationProcessId){
        return new ReservationStatusQuery(userId, reservationProcessId);
    }

    public ReservationStatusResponse toStatusResponse(ReservationProcess process){
        return new ReservationStatusResponse(process.reservationProcessId(),process.status().name(),process.expiresAt()
        ,process.activeRejectionReason(),process.reservationId());
    }

    public ListReservationQuery toQuery(long userId, ReservationListRequest request) {
        return new ListReservationQuery(userId, request.status(), request.page(), request.size());
    }

    public ReservationPageResponse toResponse(AppointmentPage page) {
        return new ReservationPageResponse(page.items().stream().map(this::toItem).toList(), page.page(), page.size(),
                page.totalElements());
    }

    private ReservationItemResponse toItem(Appointment appointment) {
        return new ReservationItemResponse(appointment.reservationId(), appointment.reservationProcessId(),
                appointment.appointmentDate(), appointment.startTime(), appointment.endTime(), appointment.professionalId(),
                appointment.professionalFirstName(), appointment.professionalLastName(), appointment.status(),
                appointment.createdAt(), appointment.confirmedAt(), appointment.cancelledAt());
    }
    public CancelReservationCommand toCommand(long userId, String reservationProcessId, CancelReservationRequest request) {
        String reason = request == null || request.reason() == null ? null : request.reason().strip();
        return new CancelReservationCommand(userId,reservationProcessId, reason == null || reason.isEmpty() ? null : reason);
    }

    public CancelReservationResponse toCancelResponse(ReservationProcess process){
        return new CancelReservationResponse(process.reservationProcessId(),process.reservationId(),process.status().name());
    }
}
