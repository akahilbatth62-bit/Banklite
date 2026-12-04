package ca.banklite.seed;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.*;
import ca.banklite.repository.*;
import ca.banklite.service.AccountService;
import ca.banklite.service.InterestCalculator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/**
 * Creates 5 demo customers (+1 admin) with ~3 months of realistic history on first start.
 * Uses a fixed random seed so every fresh start produces the same story (handy for demos and
 * screenshots), but dates are relative to "today" so the data never looks stale.
 *
 * <p>Skipped when banklite.seed.enabled=false or when users already exist (e.g. a persistent DB).
 */
@Component
@Order(1)
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "Demo123!";
    public static final String ADMIN_EMAIL = "admin@banklite.ca";
    public static final String ADMIN_PASSWORD = "Admin123!";
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final BigDecimal SAVINGS_RATE = new BigDecimal("2.25");
    private static final String[] GROCERS = {"Loblaws", "Metro", "Sobeys", "No Frills", "FreshCo", "Farm Boy"};
    private static final String[] DINING = {"Tim Hortons", "Starbucks", "Pizza Pizza", "Swiss Chalet", "A&W", "Mary Brown's"};

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final PayeeRepository payeeRepository;
    private final BillPaymentRepository billPaymentRepository;
    private final PasswordEncoder passwordEncoder;
    private final BankliteProperties properties;
    private final Clock clock;

    public DemoDataSeeder(UserRepository userRepository, AccountService accountService,
                          AccountRepository accountRepository, TransactionRepository transactionRepository,
                          PayeeRepository payeeRepository, BillPaymentRepository billPaymentRepository,
                          PasswordEncoder passwordEncoder, BankliteProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.payeeRepository = payeeRepository;
        this.billPaymentRepository = billPaymentRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    /** Profile of a demo customer: who they are and roughly how money flows. */
    record Persona(String first, String last, String employer, int salary, int rent,
                   int openingChequing, int openingSavings, int monthlySavings, int payrollOffset) {
        String email() {
            return (first + "." + last).toLowerCase(Locale.ROOT).replace("'", "") + "@demo.banklite.ca";
        }
    }

    static final List<Persona> PERSONAS = List.of(
            new Persona("Aisha", "Khan", "Shopify", 3150, 1850, 2400, 12500, 400, 3),
            new Persona("Liam", "Tremblay", "Bombardier", 2780, 1450, 1800, 6400, 250, 10),
            new Persona("Priya", "Patel", "Ontario Health", 3420, 2100, 3100, 21800, 600, 6),
            new Persona("Marc", "Gagnon", "Hydro-Quebec", 2950, 1300, 1500, 4300, 200, 1),
            new Persona("Emily", "Chen", "University of Toronto", 2600, 1650, 2050, 9100, 300, 8));

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.seed().enabled() || userRepository.count() > 0) {
            return;
        }
        Instant now = clock.instant();
        userRepository.save(new User(ADMIN_EMAIL, passwordEncoder.encode(ADMIN_PASSWORD), "Bank", "Admin", Role.ADMIN, now));

        Random random = new Random(42);
        String hash = passwordEncoder.encode(DEMO_PASSWORD); // hash once - BCrypt is slow on purpose
        List<Ledger> ledgers = new ArrayList<>();
        for (Persona p : PERSONAS) {
            User user = userRepository.save(new User(p.email(), hash, p.first(), p.last(), Role.CUSTOMER, now.minus(Duration.ofDays(400))));
            Account chequing = accountService.openAccount(user, AccountType.CHEQUING);
            Account savings = accountService.openAccount(user, AccountType.SAVINGS);
            savings.setNickname("High-Interest Savings");
            ledgers.add(new Ledger(p, user, chequing, savings));
        }

        ZoneId zone = properties.zone();
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate start = today.minusDays(91);
        List<Transaction> all = new ArrayList<>();

        for (Ledger l : ledgers) {
            Instant opening = start.atTime(9, 0).atZone(zone).toInstant();
            all.add(l.credit(l.chequing, TransactionType.DEPOSIT, bd(l.persona.openingChequing()), "Opening balance", "Account transfer-in", opening, false));
            all.add(l.credit(l.savings, TransactionType.DEPOSIT, bd(l.persona.openingSavings()), "Opening balance", "Account transfer-in", opening, false));
            l.payees = createPayees(l.user, now);
        }

        for (LocalDate day = start.plusDays(1); day.isBefore(today); day = day.plusDays(1)) {
            for (Ledger l : ledgers) {
                Persona p = l.persona;
                if ((day.toEpochDay() + p.payrollOffset()) % 14 == 0) {
                    all.add(l.credit(l.chequing, TransactionType.DEPOSIT, money(p.salary(), 0, random),
                            "Payroll - " + p.employer(), p.employer(), at(day, 6, zone, random), false));
                }
                if (day.getDayOfMonth() == 1) {
                    all.addAll(l.ownTransfer(l.chequing, null, bd(p.rent()), "Rent - e-Transfer to landlord", at(day, 10, zone, random)));
                }
                if (day.getDayOfMonth() == 2) {
                    all.addAll(l.ownTransfer(l.chequing, l.savings, bd(p.monthlySavings()), "Monthly savings", at(day, 8, zone, random)));
                }
                if (day.getDayOfMonth() == 15) {
                    all.addAll(payBill(l, l.payees.get(0), money(95, 60, random), at(day, 11, zone, random)));
                }
                if (day.getDayOfMonth() == 18) {
                    all.addAll(payBill(l, l.payees.get(1), money(85, 25, random), at(day, 11, zone, random)));
                }
                if (day.getDayOfMonth() == 22) {
                    all.addAll(payBill(l, l.payees.get(2), money(70, 70, random), at(day, 11, zone, random)));
                }
                if (day.getDayOfMonth() == 25) { // monthly credit-card statement - the biggest regular expense
                    all.addAll(payBill(l, l.payees.get(3), money(p.salary() / 3, p.salary() / 4, random), at(day, 9, zone, random)));
                }
                if (day.getDayOfWeek() == DayOfWeek.SATURDAY) {
                    all.addAll(l.debitIfFunds(TransactionType.WITHDRAWAL, money(80, 120, random),
                            "Debit purchase - " + pick(GROCERS, random), "Point of sale", at(day, 12, zone, random)));
                }
                if (random.nextInt(100) < 35) {
                    all.addAll(l.debitIfFunds(TransactionType.WITHDRAWAL, money(6, 45, random),
                            "Debit purchase - " + pick(DINING, random), "Point of sale", at(day, 13, zone, random)));
                }
                if (day.getDayOfWeek() == DayOfWeek.FRIDAY && random.nextInt(100) < 30) {
                    all.addAll(l.debitIfFunds(TransactionType.WITHDRAWAL, bd(20 * (1 + random.nextInt(5))),
                            "ATM withdrawal", "ATM - Queen St W", at(day, 18, zone, random)));
                }
                if (day.plusDays(1).getDayOfMonth() == 1) { // last day of month
                    BigDecimal interest = InterestCalculator.monthlyInterest(l.savings.getBalance(), SAVINGS_RATE);
                    if (interest.signum() > 0) {
                        all.add(l.credit(l.savings, TransactionType.INTEREST, interest, "Monthly interest (2.25% APR)",
                                "BankLite", at(day, 23, zone, random), false));
                    }
                }
            }
            // Occasional e-Transfers between demo customers ("dinner split", "concert tickets").
            if (random.nextInt(100) < 12) {
                Ledger from = ledgers.get(random.nextInt(ledgers.size()));
                Ledger to = ledgers.get(random.nextInt(ledgers.size()));
                if (from != to) {
                    String[] reasons = {"Dinner split", "Concert tickets", "Raptors game", "Cottage weekend", "Birthday gift"};
                    all.addAll(externalTransfer(from, to, money(20, 120, random), pick(reasons, random), at(day, 19, zone, random)));
                }
            }
        }

        // The ledger lines were generated in memory; persist them and the final balances together.
        all.sort(Comparator.comparing(Transaction::getCreatedAt));
        transactionRepository.saveAll(all);
        for (Ledger l : ledgers) {
            accountRepository.save(l.chequing);
            accountRepository.save(l.savings);
            // Two upcoming scheduled bill payments per customer, to show the scheduler UI.
            billPaymentRepository.save(new BillPayment(l.user, l.payees.get(0), l.chequing, money(110, 30, random), today.plusDays(5), now));
            billPaymentRepository.save(new BillPayment(l.user, l.payees.get(1), l.chequing, money(89, 10, random), today.plusDays(12), now));
        }
        log.info("Seeded demo data: {} customers, {} transactions. Customer password: {} / admin: {} {}",
                ledgers.size(), all.size(), DEMO_PASSWORD, ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private List<Payee> createPayees(User user, Instant now) {
        Random r = new Random(user.getEmail().hashCode());
        return List.of(
                payeeRepository.save(new Payee(user, "Hydro One", "Utilities", digits(r, 10), now)),
                payeeRepository.save(new Payee(user, "Rogers", "Telecom", digits(r, 12), now)),
                payeeRepository.save(new Payee(user, "Enbridge Gas", "Utilities", digits(r, 11), now)),
                payeeRepository.save(new Payee(user, "BankLite Visa", "Credit Card", "4520" + digits(r, 12), now)));
    }

    private List<Transaction> payBill(Ledger l, Payee payee, BigDecimal amount, Instant when) {
        List<Transaction> txs = l.debitIfFunds(TransactionType.BILL_PAYMENT, amount, "Bill payment - " + payee.getName(),
                payee.getName() + " #" + payee.getPayeeAccountNumber(), when);
        if (!txs.isEmpty()) {
            BillPayment bp = new BillPayment(l.user, payee, l.chequing, amount, LocalDate.ofInstant(when, properties.zone()), when);
            bp.markPaid(txs.get(0).getReferenceId(), when);
            billPaymentRepository.save(bp);
        }
        return txs;
    }

    private static List<Transaction> externalTransfer(Ledger from, Ledger to, BigDecimal amount, String reason, Instant when) {
        if (from.chequing.getBalance().compareTo(amount) < 0) {
            return List.of();
        }
        String ref = UUID.randomUUID().toString();
        from.chequing.setBalance(from.chequing.getBalance().subtract(amount));
        to.chequing.setBalance(to.chequing.getBalance().add(amount));
        return List.of(
                new Transaction(from.chequing, TransactionType.TRANSFER_OUT, amount, from.chequing.getBalance(), reason,
                        to.user.getFullName() + " " + to.chequing.getMaskedNumber(), ref, true, when),
                new Transaction(to.chequing, TransactionType.TRANSFER_IN, amount, to.chequing.getBalance(),
                        "Transfer from " + from.user.getFirstName(), from.user.getFullName() + " " + from.chequing.getMaskedNumber(), ref, true, when));
    }

    /** In-memory running balances for one customer while generating history. */
    private static final class Ledger {
        final Persona persona;
        final User user;
        final Account chequing;
        final Account savings;
        List<Payee> payees;

        Ledger(Persona persona, User user, Account chequing, Account savings) {
            this.persona = persona;
            this.user = user;
            this.chequing = chequing;
            this.savings = savings;
        }

        Transaction credit(Account a, TransactionType type, BigDecimal amount, String desc, String cp, Instant when, boolean ext) {
            a.setBalance(a.getBalance().add(amount));
            return new Transaction(a, type, amount, a.getBalance(), desc, cp, UUID.randomUUID().toString(), ext, when);
        }

        List<Transaction> debitIfFunds(TransactionType type, BigDecimal amount, String desc, String cp, Instant when) {
            if (chequing.getBalance().compareTo(amount) < 0) {
                return List.of(); // a real customer wouldn't overdraw either
            }
            chequing.setBalance(chequing.getBalance().subtract(amount));
            return List.of(new Transaction(chequing, type, amount, chequing.getBalance(), desc, cp, UUID.randomUUID().toString(), false, when));
        }

        /** to == null means money leaving the bank (e.g. rent e-Transfer to a non-customer). */
        List<Transaction> ownTransfer(Account from, Account to, BigDecimal amount, String desc, Instant when) {
            if (to == null) {
                return debitIfFunds(TransactionType.TRANSFER_OUT, amount, desc, "Interac e-Transfer", when);
            }
            if (from.getBalance().compareTo(amount) < 0) {
                return List.of();
            }
            String ref = UUID.randomUUID().toString();
            from.setBalance(from.getBalance().subtract(amount));
            to.setBalance(to.getBalance().add(amount));
            return List.of(
                    new Transaction(from, TransactionType.TRANSFER_OUT, amount, from.getBalance(), desc,
                            to.getDisplayName() + " " + to.getMaskedNumber(), ref, false, when),
                    new Transaction(to, TransactionType.TRANSFER_IN, amount, to.getBalance(), desc,
                            from.getDisplayName() + " " + from.getMaskedNumber(), ref, false, when));
        }
    }

    private static BigDecimal bd(int dollars) {
        return BigDecimal.valueOf(dollars).setScale(2);
    }

    /** base + random(0..spread) dollars and random cents, e.g. 95 + 0..60 -> 131.47 */
    private static BigDecimal money(int base, int spread, Random random) {
        long cents = base * 100L + (spread > 0 ? random.nextInt(spread * 100) : random.nextInt(100));
        return BigDecimal.valueOf(cents, 2);
    }

    private static Instant at(LocalDate day, int hour, ZoneId zone, Random random) {
        return day.atTime(hour, random.nextInt(60), random.nextInt(60)).atZone(zone).toInstant();
    }

    private static String pick(String[] options, Random random) {
        return options[random.nextInt(options.length)];
    }

    private static String digits(Random random, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }
}
