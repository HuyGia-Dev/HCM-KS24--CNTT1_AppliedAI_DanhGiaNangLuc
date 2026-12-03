package vn.rikkei.libra.loan;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.common.BadRequestException;
import vn.rikkei.libra.common.BusinessException;
import vn.rikkei.libra.common.ResourceNotFoundException;

@Service
@Transactional
public class LoanService {

    /** Mỗi lượt mượn được giữ sách 14 ngày. */
    public static final int LOAN_DAYS = 14;
    private static final int RENEW_DAYS = 7;
    private static final int MAX_RENEW_COUNT = 2;
    private static final Set<String> VALID_STATUSES = Set.of("RETURNED", "OVERDUE", "ACTIVE");

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;

    public LoanService(LoanRepository loanRepository, BookRepository bookRepository) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
    }

    public LoanResponse borrow(CreateLoanRequest req) {
        Book book = bookRepository.findById(req.bookId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sách id=" + req.bookId()));
        if (book.getAvailableCopies() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "NO_COPY_AVAILABLE", "Sách đã được mượn hết");
        }
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setReaderEmail(req.readerEmail().trim().toLowerCase());
        LocalDate today = LocalDate.now();
        loan.setBorrowedAt(today);
        loan.setDueDate(today.plusDays(LOAN_DAYS));
        return LoanResponse.from(loanRepository.save(loan));
    }

    public LoanResponse returnBook(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + loanId));
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
        loan.setReturnedAt(LocalDate.now());
        Book book = loan.getBook();
        book.setAvailableCopies(book.getAvailableCopies() + 1);
        return LoanResponse.from(loan);
    }

    /** Gia hạn lượt mượn thêm 7 ngày (tối đa 2 lần, chưa trả và chưa quá hạn). */
    public LoanResponse renew(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + loanId));
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
        LocalDate today = LocalDate.now();
        if (loan.getDueDate().isBefore(today)) {
            throw new BusinessException(HttpStatus.CONFLICT, "OVERDUE", "Lượt mượn đã quá hạn, không thể gia hạn");
        }
        int currentRenewCount = loan.getRenewCount() == null ? 0 : loan.getRenewCount();
        if (currentRenewCount >= MAX_RENEW_COUNT) {
            throw new BusinessException(HttpStatus.CONFLICT, "RENEW_LIMIT", "Lượt mượn đã đạt giới hạn gia hạn");
        }
        loan.setDueDate(loan.getDueDate().plusDays(RENEW_DAYS));
        loan.setRenewCount(currentRenewCount + 1);
        return LoanResponse.from(loan);
    }

    /** Lấy danh sách lượt mượn của một bạn đọc, tùy chọn lọc theo trạng thái. */
    @Transactional(readOnly = true)
    public List<ReaderLoanResponse> getReaderLoans(String email, String status) {
        String filterStatus = null;
        if (status != null && !status.isBlank()) {
            filterStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!VALID_STATUSES.contains(filterStatus)) {
                throw new BadRequestException("status không hợp lệ: chỉ chấp nhận RETURNED, OVERDUE, ACTIVE");
            }
        }
        String normalizedEmail = email == null ? "" : email.trim();
        LocalDate today = LocalDate.now();
        List<ReaderLoanResponse> loans = loanRepository.findByReaderEmailIgnoreCaseOrderByDueDateAscIdAsc(normalizedEmail)
                .stream()
                .map(loan -> ReaderLoanResponse.from(loan, today))
                .toList();
        if (filterStatus == null) {
            return loans;
        }
        String target = filterStatus;
        return loans.stream()
                .filter(item -> item.status().equals(target))
                .toList();
    }
}
