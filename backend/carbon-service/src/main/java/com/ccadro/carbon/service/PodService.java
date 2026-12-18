package com.ccadro.carbon.service;

import java.time.Instant;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.dto.response.PodResponse;
import com.ccadro.carbon.mapper.PodMapper;
import com.ccadro.carbon.repository.ProofOfDeliveryRepository;
import com.ccadro.carbon.repository.custom.PodRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Delivery evidence only. Whole-trip fuel and empty return are recorded on completion. */
@Service
@RequiredArgsConstructor
public class PodService {
    private final PodRepositoryCustom queries;
    private final ProofOfDeliveryRepository pods;
    private final PodMapper mapper;
    private final TripCarbonAccess access;

    @Transactional
    public PodResponse submit(PodSubmissionRequest request, String actor, String scope) {
        access.lock(request.getTripId());
        var trip = access.context(request.getTripId(), actor, scope, true);
        if (!Objects.toString(trip.get("shipment_id"))
                .equals(request.getShipmentId().toString()))
            throw TripCarbonAccess.error(HttpStatus.UNPROCESSABLE_ENTITY, "Vận đơn không thuộc chuyến");
        if (!"EN_ROUTE".equals(trip.get("status")))
            throw TripCarbonAccess.error(HttpStatus.CONFLICT, "Chỉ xác nhận giao hàng khi chuyến đang chạy");
        Integer pending = queries.countContainer(request.getShipmentId());
        if (pending != null && pending > 0)
            throw TripCarbonAccess.error(HttpStatus.CONFLICT, "Hoàn tất bàn giao container trước ePOD chuyến");
        if (pods.findByTripId(request.getTripId()).isPresent())
            throw TripCarbonAccess.error(HttpStatus.CONFLICT, "Chuyến đã có ePOD");
        var pod = mapper.toEntity(request);
        pod.setDeliveryTime(Instant.now());
        pod.setDistanceSource(request.getActualDistanceKm() == null ? "NOT_RECORDED" : "DRIVER_DECLARED");
        pod.setIsQualityApproved(false);
        var saved = pods.saveAndFlush(pod);
        queries.updateTrip(request.getTripId());
        queries.updateShipment(request.getShipmentId());
        return mapper.toResponse(saved);
    }
}
