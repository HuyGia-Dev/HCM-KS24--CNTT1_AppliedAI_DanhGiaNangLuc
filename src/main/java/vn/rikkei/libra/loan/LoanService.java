package vn.rikkei.libra.loan;

import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.common.BusinessException;
import vn.rikkei.libra.common.ResourceNotFoundException;

@Service
@Transactional
public class LoanService {

    /** Mỗi lượt mượn được giữ sách 14 ngày. */
    public static final int LOAN_DAYS = 14;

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
        loan.setDueDate(today.plusWeeks(LOAN_DAYS));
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
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        return LoanResponse.from(loan);
    }
}
