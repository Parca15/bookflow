package com.bookflow.cash.service.impl;

import com.bookflow.cash.dto.request.CloseCashRegisterRequest;
import com.bookflow.cash.dto.request.OpenCashRegisterRequest;
import com.bookflow.cash.dto.response.CashRegisterResponse;
import com.bookflow.cash.entity.CashRegister;
import com.bookflow.cash.entity.CashRegisterStatus;
import com.bookflow.cash.repository.CashRegisterRepository;
import com.bookflow.cash.service.CashRegisterService;
import com.bookflow.common.exception.ResourceAlreadyExistsException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.expense.mapper.ExpenseMapper;
import com.bookflow.expense.repository.ExpenseRepository;
import com.bookflow.payment.entity.PaymentMethod;
import com.bookflow.payment.mapper.PaymentMapper;
import com.bookflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional
public class CashRegisterServiceImpl
    implements CashRegisterService {

    private final CashRegisterRepository cashRegisterRepository;
    private final CompanyRepository companyRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;
    private final PaymentMapper paymentMapper;
    private final ExpenseMapper expenseMapper;

    @Override
    public CashRegisterResponse open(
        Long companyId,
        OpenCashRegisterRequest request
    ) {

        Company company = companyRepository.findById(companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: "
                        + companyId
                )
            );

        cashRegisterRepository
            .findByCompanyIdAndStatus(
                companyId,
                CashRegisterStatus.OPEN
            )
            .ifPresent(cashRegister -> {
                throw new ResourceAlreadyExistsException(
                    "La empresa ya tiene una caja abierta."
                );
            });

        CashRegister cashRegister =
            new CashRegister();

        cashRegister.setCompany(company);
        cashRegister.setOpeningDate(
            LocalDateTime.now()
        );
        cashRegister.setOpeningAmount(
            request.getOpeningAmount()
        );
        cashRegister.setStatus(
            CashRegisterStatus.OPEN
        );

        cashRegister =
            cashRegisterRepository.save(cashRegister);

        return toResponse(cashRegister);
    }

    @Override
    @Transactional(readOnly = true)
    public CashRegisterResponse findOpen(
        Long companyId
    ) {

        CashRegister cashRegister =
            cashRegisterRepository
                .findByCompanyIdAndStatus(
                    companyId,
                    CashRegisterStatus.OPEN
                )
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "La empresa no tiene una caja abierta."
                    )
                );

        return toResponse(cashRegister);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CashRegisterResponse> findAllByCompany(
        Long companyId
    ) {

        companyRepository.findById(companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: "
                        + companyId
                )
            );

        List<CashRegister> registers = cashRegisterRepository
            .findAllByCompanyIdOrderByOpeningDateDesc(companyId);

        return toResponses(registers);
    }

    @Override
    @Transactional(readOnly = true)
    public CashRegisterResponse findById(
        Long companyId,
        Long cashRegisterId
    ) {

        CashRegister cashRegister =
            findCashRegister(companyId, cashRegisterId);

        return toResponse(cashRegister);
    }

    @Override
    public CashRegisterResponse close(
        Long companyId,
        Long cashRegisterId,
        CloseCashRegisterRequest request
    ) {

        CashRegister cashRegister =
            findCashRegister(companyId, cashRegisterId);

        if (cashRegister.getStatus() ==
            CashRegisterStatus.CLOSED) {

            throw new ResourceAlreadyExistsException(
                "La caja ya está cerrada."
            );
        }

        Long cashRegisterIdForCalc =
            cashRegister.getId();

        BigDecimal cashPayments =
            paymentRepository
                .sumAmountByCashRegisterAndMethod(
                    cashRegisterIdForCalc,
                    PaymentMethod.CASH
                );

        BigDecimal cashExpenses =
            expenseRepository
                .sumAmountByCashRegisterAndMethod(
                    cashRegisterIdForCalc,
                    PaymentMethod.CASH
                );

        BigDecimal expectedCash =
            cashRegister.getOpeningAmount()
                .add(cashPayments)
                .subtract(cashExpenses);

        BigDecimal closingAmount =
            request.getClosingAmount();

        BigDecimal difference =
            closingAmount.subtract(expectedCash);

        cashRegister.setClosingDate(
            LocalDateTime.now()
        );

        cashRegister.setClosingAmount(
            closingAmount
        );

        cashRegister.setExpectedCashAmount(
            expectedCash
        );

        cashRegister.setCashDifference(
            difference
        );

        cashRegister.setStatus(
            CashRegisterStatus.CLOSED
        );

        cashRegister =
            cashRegisterRepository.save(cashRegister);

        return toResponse(cashRegister);
    }

    private CashRegister findCashRegister(
        Long companyId,
        Long cashRegisterId
    ) {

        return cashRegisterRepository
            .findByIdAndCompanyId(
                cashRegisterId,
                companyId
            )
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la caja con id: "
                        + cashRegisterId
                )
            );
    }

    private CashRegisterResponse toResponse(
        CashRegister cashRegister
    ) {

        CashRegisterResponse response = baseResponse(cashRegister);

        Long cashRegisterId = cashRegister.getId();

        Map<PaymentMethod, BigDecimal> paymentsByMethod = toPaymentMethodMap(
            paymentRepository.sumAmountsByMethodForCashRegister(cashRegisterId)
        );
        Map<PaymentMethod, BigDecimal> expensesByMethod = toPaymentMethodMap(
            expenseRepository.sumAmountsByMethodForCashRegister(cashRegisterId)
        );

        fillTotals(response, paymentsByMethod, expensesByMethod);

        fillMovements(
            response,
            paymentRepository.findAllByCashRegisterId(cashRegisterId),
            expenseRepository.findAllByCashRegisterId(cashRegisterId)
        );

        return response;
    }

    /**
     * Arma el historial de cajas con 4 consultas en total (sumas y movimientos de
     * todas las cajas a la vez) en lugar de 4 consultas por cada caja.
     */
    private List<CashRegisterResponse> toResponses(List<CashRegister> registers) {
        if (registers.isEmpty()) {
            return List.of();
        }

        List<Long> ids = registers.stream().map(CashRegister::getId).toList();

        Map<Long, Map<PaymentMethod, BigDecimal>> paymentSums =
            toPaymentMethodMapByRegister(paymentRepository.sumAmountsByMethodForCashRegisters(ids));
        Map<Long, Map<PaymentMethod, BigDecimal>> expenseSums =
            toPaymentMethodMapByRegister(expenseRepository.sumAmountsByMethodForCashRegisters(ids));

        Map<Long, List<com.bookflow.payment.entity.Payment>> paymentsByRegister =
            paymentRepository.findAllByCashRegisterIdIn(ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(p -> p.getCashRegister().getId()));
        Map<Long, List<com.bookflow.expense.entity.Expense>> expensesByRegister =
            expenseRepository.findAllByCashRegisterIdIn(ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(e -> e.getCashRegister().getId()));

        return registers.stream()
            .map(cashRegister -> {
                CashRegisterResponse response = baseResponse(cashRegister);
                Long id = cashRegister.getId();
                fillTotals(
                    response,
                    paymentSums.getOrDefault(id, Map.of()),
                    expenseSums.getOrDefault(id, Map.of())
                );
                fillMovements(
                    response,
                    paymentsByRegister.getOrDefault(id, List.of()),
                    expensesByRegister.getOrDefault(id, List.of())
                );
                return response;
            })
            .toList();
    }

    private void fillTotals(
        CashRegisterResponse response,
        Map<PaymentMethod, BigDecimal> paymentsByMethod,
        Map<PaymentMethod, BigDecimal> expensesByMethod
    ) {

        BigDecimal totalPayments = paymentsByMethod.values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalExpenses = expensesByMethod.values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        response.setTotalCashPayments(paymentsByMethod.getOrDefault(PaymentMethod.CASH, BigDecimal.ZERO));
        response.setTotalCardPayments(paymentsByMethod.getOrDefault(PaymentMethod.CARD, BigDecimal.ZERO));
        response.setTotalTransferPayments(paymentsByMethod.getOrDefault(PaymentMethod.TRANSFER, BigDecimal.ZERO));
        response.setTotalOtherPayments(paymentsByMethod.getOrDefault(PaymentMethod.OTHER, BigDecimal.ZERO));
        response.setTotalPayments(totalPayments);

        response.setTotalCashExpenses(expensesByMethod.getOrDefault(PaymentMethod.CASH, BigDecimal.ZERO));
        response.setTotalCardExpenses(expensesByMethod.getOrDefault(PaymentMethod.CARD, BigDecimal.ZERO));
        response.setTotalTransferExpenses(expensesByMethod.getOrDefault(PaymentMethod.TRANSFER, BigDecimal.ZERO));
        response.setTotalOtherExpenses(expensesByMethod.getOrDefault(PaymentMethod.OTHER, BigDecimal.ZERO));
        response.setTotalExpenses(totalExpenses);

        response.setNetResult(totalPayments.subtract(totalExpenses));
    }

    private void fillMovements(
        CashRegisterResponse response,
        List<com.bookflow.payment.entity.Payment> paymentEntities,
        List<com.bookflow.expense.entity.Expense> expenseEntities
    ) {
        List<com.bookflow.payment.dto.response.PaymentResponse> paymentResponses =
            paymentEntities.stream()
                .map(paymentMapper::toResponse)
                .sorted(Comparator.comparing(
                    com.bookflow.payment.dto.response.PaymentResponse::getPaymentDate))
                .toList();
        response.setPayments(paymentResponses);

        List<com.bookflow.expense.dto.response.ExpenseResponse> expenseResponses =
            expenseEntities.stream()
                .map(expenseMapper::toResponse)
                .sorted(Comparator.comparing(
                    com.bookflow.expense.dto.response.ExpenseResponse::getExpenseDate))
                .toList();
        response.setExpenses(expenseResponses);
    }

    private CashRegisterResponse baseResponse(CashRegister cashRegister) {
        CashRegisterResponse response = new CashRegisterResponse();

        response.setId(cashRegister.getId());
        response.setCompanyId(cashRegister.getCompany().getId());
        response.setOpeningDate(cashRegister.getOpeningDate());
        response.setClosingDate(cashRegister.getClosingDate());
        response.setOpeningAmount(cashRegister.getOpeningAmount());
        response.setClosingAmount(cashRegister.getClosingAmount());
        response.setExpectedCashAmount(cashRegister.getExpectedCashAmount());
        response.setCashDifference(cashRegister.getCashDifference());
        response.setStatus(cashRegister.getStatus());
        return response;
    }

    private Map<Long, Map<PaymentMethod, BigDecimal>> toPaymentMethodMapByRegister(
        List<Object[]> rows
    ) {
        Map<Long, Map<PaymentMethod, BigDecimal>> result = new java.util.HashMap<>();
        if (rows == null) {
            return result;
        }
        for (Object[] row : rows) {
            BigDecimal amount = (BigDecimal) row[2];
            result.computeIfAbsent((Long) row[0], k -> new java.util.EnumMap<>(PaymentMethod.class))
                .put((PaymentMethod) row[1], amount != null ? amount : BigDecimal.ZERO);
        }
        return result;
    }

    private Map<PaymentMethod, BigDecimal> toPaymentMethodMap(
        List<Object[]> rows
    ) {
        Map<PaymentMethod, BigDecimal> result = new java.util.EnumMap<>(PaymentMethod.class);
        for (Object[] row : rows) {
            PaymentMethod method = (PaymentMethod) row[0];
            BigDecimal amount = (BigDecimal) row[1];
            result.put(method, amount != null ? amount : BigDecimal.ZERO);
        }
        return result;
    }
}
