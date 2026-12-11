package com.bookflow.expense.service.impl;

import com.bookflow.cash.entity.CashRegister;
import com.bookflow.cash.entity.CashRegisterStatus;
import com.bookflow.cash.repository.CashRegisterRepository;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.expense.dto.request.CreateExpenseRequest;
import com.bookflow.expense.dto.response.ExpenseResponse;
import com.bookflow.expense.entity.Expense;
import com.bookflow.expense.mapper.ExpenseMapper;
import com.bookflow.expense.repository.ExpenseRepository;
import com.bookflow.expense.service.ExpenseService;
import com.bookflow.payment.entity.PaymentMethod;
import com.bookflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ExpenseServiceImpl implements ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final CompanyRepository companyRepository;
    private final CashRegisterRepository cashRegisterRepository;
    private final ExpenseMapper expenseMapper;
    private final PaymentRepository paymentRepository;

    @Override
    public ExpenseResponse create(Long companyId, CreateExpenseRequest request) {
        Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la empresa con id: " + companyId));

        CashRegister cashRegister = cashRegisterRepository
            .findByCompanyIdAndStatus(companyId, CashRegisterStatus.OPEN)
            .orElseThrow(() -> new ResourceNotFoundException("La empresa no tiene una caja abierta."));

        if (request.getPaymentMethod() == PaymentMethod.CASH) {
            validateEnoughCash(cashRegister, request.getAmount());
        }

        Expense expense = new Expense();
        expense.setCompany(company);
        expense.setCashRegister(cashRegister);
        expense.setAmount(request.getAmount());
        expense.setExpenseDate(LocalDateTime.now());
        expense.setCategory(request.getCategory());
        expense.setPaymentMethod(request.getPaymentMethod());
        expense.setDescription(request.getDescription());

        expense = expenseRepository.save(expense);
        return expenseMapper.toResponse(expense);
    }

    @Override
    @Transactional(readOnly = true)
    public ExpenseResponse findById(Long companyId, Long expenseId) {
        Expense expense = expenseRepository
            .findByIdAndCompanyId(expenseId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró el gasto con id: " + expenseId));
        return expenseMapper.toResponse(expense);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAllByCompany(Long companyId) {
        companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la empresa con id: " + companyId));
        return expenseRepository.findAllByCompanyId(companyId)
            .stream().map(expenseMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAllByCashRegister(Long companyId, Long cashRegisterId) {
        cashRegisterRepository.findByIdAndCompanyId(cashRegisterId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la caja con id: " + cashRegisterId));
        return expenseRepository.findAllByCashRegisterId(cashRegisterId)
            .stream().map(expenseMapper::toResponse).toList();
    }

    /**
     * Un gasto en efectivo sale de la caja: no puede superar el efectivo que
     * hay en ella (base inicial + pagos en efectivo - gastos en efectivo).
     */
    private void validateEnoughCash(CashRegister cashRegister, BigDecimal amount) {
        BigDecimal available = nz(cashRegister.getOpeningAmount())
            .add(nz(paymentRepository.sumAmountByCashRegisterAndMethod(cashRegister.getId(), PaymentMethod.CASH)))
            .subtract(nz(expenseRepository.sumAmountByCashRegisterAndMethod(cashRegister.getId(), PaymentMethod.CASH)));
        if (amount != null && amount.compareTo(available) > 0) {
            NumberFormat money = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CO"));
            throw new BusinessException("En la caja solo hay $" + money.format(available.max(BigDecimal.ZERO))
                + " en efectivo. Registra el gasto con otro método de pago o revisa el valor.");
        }
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
