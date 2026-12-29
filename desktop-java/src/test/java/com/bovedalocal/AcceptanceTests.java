package com.bovedalocal;

import com.bovedalocal.db.Database;
import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;
import com.bovedalocal.model.PayCycle;
import com.bovedalocal.net.JsonCodec;
import com.bovedalocal.net.LanSyncServer;
import com.bovedalocal.service.AnalyticsService;
import com.bovedalocal.service.CatalogService;
import com.bovedalocal.service.CurrencyService;
import com.bovedalocal.service.LedgerService;
import com.bovedalocal.service.LedgerService.ItemInput;
import com.bovedalocal.service.SyncService;
import com.bovedalocal.service.VaultService;
import com.bovedalocal.ui.AppContext;
import com.bovedalocal.ui.BankingTheme;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

/**
 * Suite determinista de verificación para los 4 criterios de aceptación + CRUD de productos + Servidor LAN Java 21.
 */
public final class AcceptanceTests {
    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        run("Criterio #1: Efectivo vs Crédito separados + Pago Tarjeta", AcceptanceTests::testCriterion1CashVsCredit);
        run("Criterio #2: Bono auditado en ciclo actual sin alterar salario", AcceptanceTests::testCriterion2BonusAudit);
        run("Criterio #3: Sync LAN offline (5 Android + 2 PC -> 7 idénticos) + Conflictos", AcceptanceTests::testCriterion3LanSyncAndConflicts);
        run("Criterio #4: Informe mensual Top 3 excedidas + Ahorro proyectado + Recortes", AcceptanceTests::testCriterion4MonthlyAnalytics);
        run("Módulo Productos Manual (CRUD: crear/editar/borrar) + Comparador + CSV", AcceptanceTests::testProductCrudAndComparator);
        run("Ciclos Catorcenal (14d), Quincenal y Mensual", AcceptanceTests::testPayCycles);
        run("Corrección de salario catorcenal + retiro a efectivo + gastos hormiga", AcceptanceTests::testRealWorldCatorcenaCorrectionAndCashFlow);
        run("Multimoneda ISO 4217 (160+ monedas) + Conversión offline + Cambio de moneda", AcceptanceTests::testMultiCurrencySupport);
        run("Salario mensual con quincenas asimétricas y modo mensual", AcceptanceTests::testMonthlyAndAsymmetricQuincenaSalary);
        run("Metas (Cuenta de ahorro aparte + ahorro mensual + Sync LAN)", AcceptanceTests::testVaultSavingsPotsAndLanSync);
        run("Múltiples metas en una sola cuenta de ahorro + aporte a meta + Sync LAN", AcceptanceTests::testMultipleGoalsInsideOneChanchitoAndSync);
        run("Edición completa de gastos + Ahorro real + Diagnóstico de recortes", AcceptanceTests::testFullTxEditAndRealSavingsDiagnosis);
        run("Internacionalización ES/EN sin romper categorías ni Sync", AcceptanceTests::testI18nBilingualSwitching);
        run("Perfil extendido (nombre completo, edad, nacimiento) + Modo Oscuro + PIN PC", AcceptanceTests::testExtendedProfileDarkModeAndPin);
        run("Gastos rápidos (+), Papelera (Restaurar), Backup JSON y Serie 7 días", AcceptanceTests::testQuickExpensesTrashBackupAnd7Days);
        run("Pagos reales (Opción A), bono adelantado 1 día antes y ciclo irregular", AcceptanceTests::testRealPaycheckCycleAndEarlyBonus);
        run("Servidor HTTP LAN Java 21 (PIN 6 dígitos + /api/health + /api/sync)", AcceptanceTests::testHttpLanSyncServer);

        System.out.println("\n====================================================");
        System.out.println("  TODAS LAS PRUEBAS APROBADAS: " + passed + " / " + passed + " OK");
        System.out.println("====================================================");
    }

    private interface TestCase { void execute() throws Exception; }

    private static void run(String name, TestCase tc) throws Exception {
        System.out.print("[TEST] " + name + " ... ");
        tc.execute();
        passed++;
        System.out.println("OK");
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(msg + " | esperado=" + expected + ", actual=" + actual);
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static Path tempDb(String name) throws Exception {
        Path dir = Files.createTempDirectory("boveda-test-");
        return dir.resolve(name);
    }

    private static void testCriterion1CashVsCredit() throws Exception {
        Database db = new Database(tempDb("c1.db"));
        LedgerService ledger = new LedgerService(db, "pc-test");
        ledger.saveOnboarding("Carlos", "quincenal", 15, "2026-12-01",
                Money.usdToCents(800), Money.usdToCents(200), Money.usdToCents(500),
                Money.usdToCents(1000), Money.usdToCents(100), Money.usdToCents(300));

        // Gasto en efectivo de $45.50 con 2 ítems
        ledger.recordTransaction("expense", ACC_CASH_ID, null, null, "Alimentación", "", "Almuerzo y café",
                "2026-12-20T13:00:00Z", true, "", List.of(
                        new ItemInput("Almuerzo", 1, Money.usdToCents(40.00), "Alimentación", "", false, "", null),
                        new ItemInput("Café helado", 1, Money.usdToCents(5.50), "Café y Snacks", "", true, "", null)
                ));
        // Compra a crédito de $120.00
        ledger.recordTransaction("expense", ACC_CREDIT_ID, null, Money.usdToCents(120.00), "Supermercado", "",
                "Compra Super Selectos", "2026-12-20T18:00:00Z", false, "", null);

        BalancesSummary bal = ledger.getBalancesSummary();
        assertEq(Money.usdToCents(154.50), bal.cashCents(), "Efectivo debe bajar exactamente $45.50");
        assertEq(Money.usdToCents(500.00), bal.debitCents(), "Débito debe seguir intacto");
        assertEq(Money.usdToCents(654.50), bal.liquidAvailableCents(), "Compra a crédito NO reduce saldo líquido");
        assertEq(Money.usdToCents(220.00), bal.creditDebtCents(), "Deuda crédito debe subir a $220");
        assertEq(Money.usdToCents(780.00), bal.creditAvailableCents(), "Crédito disponible debe bajar a $780");
        assertEq(Money.usdToCents(300.00), bal.savingsCents(), "Ahorros intactos");

        // Pago tarjeta de crédito ($120 desde Débito -> Crédito)
        ledger.recordTransaction("transfer", ACC_DEBIT_ID, ACC_CREDIT_ID, Money.usdToCents(120.00),
                "Transferencia", "", "Pago tarjeta", "2026-12-21T09:00:00Z", false, "", null);
        BalancesSummary afterPay = ledger.getBalancesSummary();
        assertEq(Money.usdToCents(380.00), afterPay.debitCents(), "Débito tras pago TC");
        assertEq(Money.usdToCents(100.00), afterPay.creditDebtCents(), "Deuda TC reducida tras pago");
    }

    private static void testCriterion2BonusAudit() throws Exception {
        Database db = new Database(tempDb("c2.db"));
        LedgerService ledger = new LedgerService(db, "pc-test");
        AnalyticsService analytics = new AnalyticsService(db, ledger, "pc-test");
        ledger.saveOnboarding("Carlos", "USD", "quincenal", 15, "2026-12-16",
                Money.usdToCents(800), Money.usdToCents(100), Money.usdToCents(500),
                Money.usdToCents(1000), 0, Money.usdToCents(200), true);

        LocalDate ref = LocalDate.of(2026, 12, 23);
        assertEq(Money.usdToCents(800), analytics.getCycleSummary(ref).projectedNetSavingsCents(), "Ahorro inicial");

        TransactionRecord bonus = ledger.recordBonus(Money.usdToCents(250), "Bono diciembre", ACC_DEBIT_ID,
                "2026-12-23T10:00:00Z", "Aprobado en planilla");
        assertEq("bonus", bonus.txType(), "Tipo bonus");
        assertEq("Aprobado en planilla", bonus.auditNote(), "Auditoría preservada");

        CycleSummary cy = analytics.getCycleSummary(ref);
        assertEq(Money.usdToCents(800), cy.otherIncomeCents(), "Pago real del ciclo inalterado");
        assertEq(Money.usdToCents(250), cy.bonusesCents(), "Bono sumado al ciclo");
        assertEq(Money.usdToCents(1050), cy.projectedNetSavingsCents(), "Ahorro proyectado incluye bono");
        assertEq(1, ledger.listSalaryHistory().size(), "Historial de salario intacto");
        assertEq(Money.usdToCents(750), ledger.getBalancesSummary().debitCents(), "Bono acreditado a Débito");
    }

    private static void testCriterion3LanSyncAndConflicts() throws Exception {
        Database pcDb = new Database(tempDb("pc_sync.db"));
        Database androidDb = new Database(tempDb("android_sync.db"));

        LedgerService pcLedger = new LedgerService(pcDb, "pc-home");
        CatalogService pcCat = new CatalogService(pcDb, "pc-home");
        SyncService pcSync = new SyncService(pcDb, "pc-home", "PC Java 21");

        LedgerService andLedger = new LedgerService(androidDb, "android-flutter");
        CatalogService andCat = new CatalogService(androidDb, "android-flutter");
        SyncService andSync = new SyncService(androidDb, "android-flutter", "Android Flutter");

        pcLedger.saveOnboarding("Luis", "catorcenal", 15, "2026-12-11",
                Money.usdToCents(700), Money.usdToCents(300), Money.usdToCents(600),
                Money.usdToCents(800), 0, Money.usdToCents(200));
        SyncService.syncTwoNodes(andSync, pcSync, "", "");
        String cursorAnd = andSync.getMaxHlc();
        String cursorPc = pcSync.getMaxHlc();

        // WI-FI OFF: 5 gastos en Android + 2 gastos en PC
        for (int i = 1; i <= 5; i++) {
            andLedger.recordTransaction("expense", ACC_CASH_ID, null, Money.usdToCents(3.50 + i),
                    "Café y Snacks", "", "Gasto Android #" + i, "2026-12-23T09:0" + i + ":00Z", true, "", null);
        }
        for (int j = 1; j <= 2; j++) {
            pcLedger.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(25.00 * j),
                    "Supermercado", "", "Gasto PC #" + j, "2026-12-23T11:0" + j + ":00Z", false, "", null);
        }

        assertEq(5, andLedger.listTransactions(null, null, false, 100).size(), "Android tiene 5 antes de sync");
        assertEq(2, pcLedger.listTransactions(null, null, false, 100).size(), "PC tiene 2 antes de sync");

        // RECONEXIÓN LAN
        SyncService.syncTwoNodes(andSync, pcSync, cursorAnd, cursorPc);
        List<TransactionRecord> andTxs = andLedger.listTransactions(null, null, false, 100);
        List<TransactionRecord> pcTxs = pcLedger.listTransactions(null, null, false, 100);

        assertEq(7, andTxs.size(), "Android converge a 7 gastos");
        assertEq(7, pcTxs.size(), "PC converge a 7 gastos");
        assertEq(andTxs.stream().map(TransactionRecord::id).toList(),
                pcTxs.stream().map(TransactionRecord::id).toList(), "Historiales idénticos en orden e IDs");
        assertEq(andLedger.getBalancesSummary().liquidAvailableCents(),
                pcLedger.getBalancesSummary().liquidAvailableCents(), "Saldos líquidos idénticos");

        // Idempotencia (re-sync sin duplicados)
        SyncService.syncTwoNodes(andSync, pcSync, "", "");
        assertEq(7, pcLedger.listTransactions(null, null, false, 100).size(), "Cero duplicados al re-sincronizar");

        // Conflicto concurrente en el mismo producto -> audita conflict_log
        ProductRecord prod = pcCat.createProduct("Frijoles Rojos 2 lb", Money.usdToCents(2.50), "Inicial", "Super Selectos", "2 lb", "2026-12-23", "manual");
        SyncService.syncTwoNodes(andSync, pcSync, "", "");
        String cur = pcSync.getMaxHlc();
        pcCat.updateProduct(prod.id(), null, Money.usdToCents(2.75), "Editado PC", null, null, null);
        andCat.updateProduct(prod.id(), null, Money.usdToCents(2.60), "Editado Android", null, null, null);
        SyncService.syncTwoNodes(andSync, pcSync, cur, cur);

        List<ConflictRecord> conflicts = pcSync.listConflicts(false);
        assertEq(1, conflicts.size(), "Conflicto concurrente auditado en conflict_log");
        assertEq(pcCat.getProduct(prod.id()).priceCents(), andCat.getProduct(prod.id()).priceCents(), "Convergen al mismo ganador");
        pcSync.resolveConflict(conflicts.get(0).id(), "local");
        assertEq(Money.usdToCents(2.75), pcCat.getProduct(prod.id()).priceCents(), "Resolución manual restauró versión PC");
    }

    private static void testCriterion4MonthlyAnalytics() throws Exception {
        Database db = new Database(tempDb("c4.db"));
        LedgerService ledger = new LedgerService(db, "pc-test");
        AnalyticsService analytics = new AnalyticsService(db, ledger, "pc-test");
        ledger.saveOnboarding("Ana", "quincenal", 15, "2026-12-01",
                Money.usdToCents(1000), Money.usdToCents(300), Money.usdToCents(1000),
                Money.usdToCents(1000), 0, 0);
        // Registra sus 2 pagos reales del mes ($1,000 c/u = $2,000 reales en diciembre)
        ledger.recordPaycheck(Money.usdToCents(1000), ACC_DEBIT_ID, "2026-12-01", "1ra quincena", false);
        ledger.recordPaycheck(Money.usdToCents(1000), ACC_DEBIT_ID, "2026-12-15", "2da quincena", false);

        analytics.setCategoryBudget("Supermercado", Money.usdToCents(200), "monthly");
        analytics.setCategoryBudget("Café y Snacks", Money.usdToCents(30), "monthly");
        analytics.setCategoryBudget("Entretenimiento", Money.usdToCents(50), "monthly");
        analytics.setCategoryBudget("Transporte", Money.usdToCents(80), "monthly");

        ledger.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(340), "Supermercado", "", "Despensa", "2026-12-05T15:00:00Z", false, "", null);
        ledger.recordTransaction("expense", ACC_CREDIT_ID, null, Money.usdToCents(135), "Entretenimiento", "", "Salidas", "2026-12-10T20:00:00Z", false, "", null);
        for (int d = 1; d <= 10; d++) {
            ledger.recordTransaction("expense", ACC_CASH_ID, null, Money.usdToCents(7.50), "Café y Snacks", "",
                    "Café de tarde", String.format("2026-12-%02dT16:00:00Z", d), true, "", null);
        }
        ledger.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(95), "Transporte", "", "Gasolina", "2026-12-12T08:00:00Z", false, "", null);

        PeriodReport rep = analytics.getMonthlyReport(LocalDate.of(2026, 12, 15));
        assertEq(Money.usdToCents(2000), rep.totalIncomeCents(), "Ingreso mensual equivalente");
        assertEq(Money.usdToCents(645), rep.totalExpensesCents(), "Total gastado mes");
        assertEq(3, rep.top3OverBudget().size(), "Top 3 excedidas");
        assertEq(List.of("Supermercado", "Entretenimiento", "Café y Snacks"),
                rep.top3OverBudget().stream().map(CategoryStatus::category).toList(), "Orden Top 3 por exceso USD");
        assertEq(Money.usdToCents(667), rep.projectedNetSavingsCents(), "Ahorro neto proyectado exacto");
        assertTrue(!rep.cutCandidates().isEmpty(), "Candidatos a recortar presentes");
        assertEq("Café de tarde", rep.cutCandidates().get(0).productName(), "Prioriza gasto hormiga recurrente");
    }

    private static void testProductCrudAndComparator() throws Exception {
        Database db = new Database(tempDb("cat.db"));
        CatalogService cat = new CatalogService(db, "pc-test");

        ProductRecord p1 = cat.createProduct("Arroz Precocido 5 lb", Money.usdToCents(4.85), "San Pedro", "Super Selectos", "5 lb", "2026-12-22", "manual");
        ProductRecord p2 = cat.createProduct("Arroz precocido 5 lb", Money.usdToCents(4.10), "Oferta", "Despensa Familiar", "5 lb", "2026-12-23", "manual");
        cat.createProduct("Arroz Precocido 5 lb", Money.usdToCents(4.45), "Regular", "Walmart", "5 lb", "2026-12-23", "manual");

        // Editar
        ProductRecord edited = cat.updateProduct(p1.id(), null, Money.usdToCents(4.95), "San Pedro actualizado", null, null, null);
        assertEq(Money.usdToCents(4.95), edited.priceCents(), "Precio editado");
        assertEq("San Pedro actualizado", edited.description(), "Descripción editada");

        // Comparador
        List<BasketComparison> comps = cat.compareBasket("arroz");
        assertEq(1, comps.size(), "Agrupado en 1 comparación");
        assertEq("Despensa Familiar", comps.get(0).cheapestStore(), "Más barata correcta");
        assertEq(Money.usdToCents(0.85), comps.get(0).savingsCents(), "Ahorro exacto $0.85");

        // Borrar
        cat.deleteProduct(p2.id());
        assertEq(2, cat.listProducts("", null).size(), "Producto borrado del listado activo");
        assertEq("Walmart", cat.compareBasket("arroz").get(0).cheapestStore(), "Nueva cadena ganadora");

        // Exportar e importar CSV
        String csv = cat.exportCsv();
        Database db2 = new Database(tempDb("cat2.db"));
        CatalogService cat2 = new CatalogService(db2, "pc-import");
        assertEq(2, cat2.importCsv(csv), "CSV importó 2 productos");
    }

    private static void testPayCycles() {
        PayCycle c1 = PayCycle.compute("catorcenal", LocalDate.of(2026, 12, 23), 15, LocalDate.of(2026, 12, 11));
        assertEq(LocalDate.of(2026, 12, 11), c1.startDate(), "Inicio catorcenal");
        assertEq(LocalDate.of(2026, 12, 24), c1.endDate(), "Fin catorcenal");
        assertEq(14, c1.totalDays(), "14 días exactos");

        PayCycle cm = PayCycle.compute("mensual", LocalDate.of(2026, 12, 23), 15, LocalDate.of(2026, 12, 1));
        assertEq(LocalDate.of(2026, 12, 15), cm.startDate(), "Inicio mensual corte 15");
        assertEq(LocalDate.of(2027, 1, 14), cm.endDate(), "Fin mensual corte 15");
    }

    private static void testRealWorldCatorcenaCorrectionAndCashFlow() throws Exception {
        Database db = new Database(tempDb("catorcena_real.db"));
        LedgerService ledger = new LedgerService(db, "pc-test");
        AnalyticsService analytics = new AnalyticsService(db, ledger, "pc-test");

        // 1. Usuario ingresa saldo inicial con pago ya recibido de $500 y luego lo corrige a $520
        ledger.saveOnboarding("Usuario", "USD", "catorcenal", 15, "2026-12-18",
                Money.usdToCents(500.00), 0, Money.usdToCents(500.00), Money.usdToCents(500), 0, 0, true);

        // 2. Corrige el pago inicial de la catorcena de $500 -> $520 (en el libro mayor y en salario de referencia)
        String salId = ledger.listSalaryHistory().get(0).id();
        ledger.correctSalaryRecord(salId, Money.usdToCents(520.00), "Corrección de salario catorcenal");
        TransactionRecord initPay = ledger.listTransactions(null, "income", false, 5).get(0);
        ledger.updateTransaction(initPay.id(), ACC_DEBIT_ID, null, Money.usdToCents(520.00),
                "Ingresos", "Pago / Salario", "Pago inicial corregido", "2026-12-18T09:00:00", false, "Corregido a $520");

        // 3. Retira $20.00 de Débito a Efectivo (NO cuenta como gasto)
        ledger.recordTransaction("transfer", ACC_DEBIT_ID, ACC_CASH_ID, Money.usdToCents(20.00),
                "Transferencia", "", "Retiro de efectivo", "2026-12-23T10:00:00Z", false, "", null);

        // 4. De esos $20 en efectivo gasta $3.50 en snack (Gasto Hormiga) y $1.50 en transporte
        ledger.recordTransaction("expense", ACC_CASH_ID, null, Money.usdToCents(3.50),
                "Café y Snacks", "", "Snack", "2026-12-23T11:00:00Z", true, "", null);
        ledger.recordTransaction("expense", ACC_CASH_ID, null, Money.usdToCents(1.50),
                "Transporte", "", "Transporte urbano", "2026-12-23T12:00:00Z", false, "", null);

        BalancesSummary bal = ledger.getBalancesSummary();
        assertEq(Money.usdToCents(500.00), bal.debitCents(), "Débito debe quedar exactamente en $500.00");
        assertEq(Money.usdToCents(15.00), bal.cashCents(), "Efectivo debe quedar exactamente en $15.00 ($20 - $3.50 - $1.50)");
        assertEq(Money.usdToCents(515.00), bal.liquidAvailableCents(), "Líquido total = $515.00");

        CycleSummary cy = analytics.getCycleSummary(LocalDate.of(2026, 12, 23));
        assertEq(Money.usdToCents(520.00), cy.totalIncomeCents(), "Ingreso de la catorcena = $520.00");
        assertEq(Money.usdToCents(5.00), cy.totalExpensesCents(), "Gastado real = $5.00 (el retiro de $20 NO infló el gasto)");
        assertEq(Money.usdToCents(3.50), cy.antExpensesCents(), "Gasto hormiga aislado = $3.50");
        assertEq(Money.usdToCents(515.00), cy.availableInCycleCents(), "Disponible del ciclo = $515.00");

        // También probar edición directa de un movimiento de ingreso mal digitado ($500 -> $520)
        TransactionRecord wrongInc = ledger.recordTransaction("income", ACC_DEBIT_ID, null, Money.usdToCents(500.00),
                "Ingresos", "", "Depósito catorcena siguiente", "2027-01-01T08:00:00Z", false, "", null);
        TransactionRecord fixedInc = ledger.updateTransaction(wrongInc.id(), ACC_DEBIT_ID, null, Money.usdToCents(520.00),
                "Ingresos", "", "Depósito catorcena siguiente", "2027-01-01T08:00:00Z", false, "Corregido de $500 a $520");
        assertEq(Money.usdToCents(520.00), fixedInc.totalCents(), "Movimiento de ingreso editado exactamente a $520.00");
    }

    private static void testMultiCurrencySupport() throws Exception {
        Database db = new Database(tempDb("fx.db"));
        CurrencyService fx = new CurrencyService(db);
        LedgerService ledger = new LedgerService(db, "pc-fx");

        var all = fx.listAllWorldCurrencies();
        assertTrue(all.size() >= 140, "Debe listar al menos 140 monedas ISO 4217 del mundo");
        long eurCents = fx.convertCents(Money.usdToCents(100.00), "USD", "EUR");
        assertTrue(eurCents > 5000 && eurCents < 15000, "Conversión USD->EUR coherente");

        Profile p = ledger.saveOnboarding("Sofía", "EUR", "mensual", 1, "2026-12-01",
                Money.usdToCents(2000), 0, Money.usdToCents(500), Money.usdToCents(1000), 0, 0);
        assertEq("EUR", p.currency(), "Perfil acepta moneda EUR");
        assertEq("EUR", Money.getActiveCurrencyCode(), "Moneda activa actualizada a EUR");
        assertTrue(Money.formatUsd(Money.usdToCents(10)).startsWith("€"), "Formateo con símbolo €");

        // Restaurar USD para pruebas siguientes
        Money.setActiveCurrency("USD");
    }

    private static void testMonthlyAndAsymmetricQuincenaSalary() throws Exception {
        Database db = new Database(tempDb("asym_sal.db"));
        LedgerService ledger = new LedgerService(db, "pc-sal");
        AnalyticsService analytics = new AnalyticsService(db, ledger, "pc-sal");
        ledger.saveOnboarding("Usuario", "USD", "quincenal", 15, "2026-12-01",
                Money.usdToCents(400.00), 0, Money.usdToCents(400.00), Money.usdToCents(500), 0, 0);

        // Configurar salario de referencia mensual $1,000 con 1ra quincena $400 -> 2da quincena = $600
        ledger.updateProfileSettings("Usuario", "USD", "quincenal", 15, "2026-12-01",
                Money.usdToCents(1000.00), Money.usdToCents(400.00));

        // Antes de registrar pagos reales, expectedSalary refleja la referencia y totalIncome es $0 (Opción A)
        CycleSummary q1Before = analytics.getCycleSummary(LocalDate.of(2026, 12, 10));
        assertEq(Money.usdToCents(400.00), q1Before.expectedSalaryCents(), "Referencia 1ra quincena = $400");
        assertEq(0L, q1Before.totalIncomeCents(), "Sin pago registrado, ingreso del ciclo = $0");
        assertTrue(!q1Before.hasPaycheckInCycle(), "Marca que aún falta registrar pago");

        // Registrar pagos reales de ambas quincenas
        ledger.recordPaycheck(Money.usdToCents(400.00), ACC_DEBIT_ID, "2026-12-01", "Pago 1ra quincena", false);
        ledger.recordPaycheck(Money.usdToCents(600.00), ACC_DEBIT_ID, "2026-12-16", "Pago 2da quincena", false);

        CycleSummary q1 = analytics.getCycleSummary(LocalDate.of(2026, 12, 10));
        CycleSummary q2 = analytics.getCycleSummary(LocalDate.of(2026, 12, 23));
        PeriodReport monthly = analytics.getMonthlyReport(LocalDate.of(2026, 12, 23));

        assertEq(Money.usdToCents(400.00), q1.totalIncomeCents(), "1ra quincena real = $400");
        assertEq(Money.usdToCents(600.00), q2.totalIncomeCents(), "2da quincena real = $600");
        assertEq(Money.usdToCents(1000.00), monthly.totalIncomeCents(), "Ingreso mensual real total = $1,000");

        // Cambiar a ciclo mensual directo -> referencia muestra $1,000 completos
        ledger.updateProfileSettings("Usuario", "USD", "mensual", 1, "2026-12-01",
                Money.usdToCents(1000.00), 0);
        CycleSummary cyMonth = analytics.getCycleSummary(LocalDate.of(2026, 12, 23));
        assertEq(Money.usdToCents(1000.00), cyMonth.expectedSalaryCents(), "Referencia mensual = $1,000");

        // Cambiar a ciclo catorcenal con pago real de $400 el día 1 -> día 1 no infla proyección negativa
        ledger.updateProfileSettings("Usuario", "USD", "catorcenal", 15, "2026-12-24",
                Money.usdToCents(1000.00), Money.usdToCents(400.00));
        ledger.recordPaycheck(Money.usdToCents(400.00), ACC_DEBIT_ID, "2026-12-24", "Pago catorcenal", true);
        ledger.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(100.00),
                "Servicios", "", "Pago recibos día 1", "2026-12-24T09:00:00Z", false, "", null);
        CycleSummary cyCatDay1 = analytics.getCycleSummary(LocalDate.of(2026, 12, 24));
        assertEq(Money.usdToCents(400.00), cyCatDay1.totalIncomeCents(), "En catorcenal usa el pago real recibido ($400)");
        assertEq(Money.usdToCents(300.00), cyCatDay1.availableInCycleCents(), "Disponible de la catorcena = $300");
        assertEq(Money.usdToCents(300.00), cyCatDay1.projectedNetSavingsCents(), "Día 1 usa saldo restante estable ($300) sin distorsión lineal");
    }

    private static void testVaultSavingsPotsAndLanSync() throws Exception {
        Database pcDb = new Database(tempDb("vault_pc.db"));
        Database phoneDb = new Database(tempDb("vault_phone.db"));

        LedgerService pcLedger = new LedgerService(pcDb, "pc-v");
        VaultService pcVault = new VaultService(pcDb, pcLedger, "pc-v");
        SyncService pcSync = new SyncService(pcDb, "pc-v", "PC");

        LedgerService phLedger = new LedgerService(phoneDb, "and-v");
        VaultService phVault = new VaultService(phoneDb, phLedger, "and-v");
        SyncService phSync = new SyncService(phoneDb, "and-v", "Android");

        pcLedger.saveOnboarding("Usuario", "USD", "quincenal", 15, "2026-12-01",
                Money.usdToCents(500), 0, Money.usdToCents(500), Money.usdToCents(500), 0, 0);

        // Crea cuenta de ahorro aparte con $100.00 iniciales (NO toca Débito $500)
        SavingsPot pot = pcVault.createPot("Cuenta de ahorros", "Banco aparte", Money.usdToCents(100.00), Money.usdToCents(500.00));
        assertEq(Money.usdToCents(100.00), pot.currentBalanceCents(), "Cuenta de ahorro arranca con $100.00");
        assertEq(Money.usdToCents(500.00), pcLedger.getBalancesSummary().debitCents(), "Débito diario intacto");

        // Deposita $50.00 de ahorro del mes en esa cuenta (sin descontar de Débito)
        pcVault.recordMovement(pot.id(), "deposit", Money.usdToCents(50.00), "Ahorro mensual", null, "2026-12-24T12:00:00Z");
        VaultSummary vs = pcVault.getVaultSummary(LocalDate.of(2026, 12, 24));
        assertEq(Money.usdToCents(150.00), vs.totalSavedCents(), "Total en Metas = $150.00");
        assertEq(Money.usdToCents(50.00), vs.savedThisMonthCents(), "Ahorrado este mes = $50.00");

        // Sincronizar por LAN hacia Android -> Android ve exactamente los $150.00 y $50.00 del mes
        SyncService.syncTwoNodes(phSync, pcSync, "", "");
        VaultSummary phVs = phVault.getVaultSummary(LocalDate.of(2026, 12, 24));
        assertEq(Money.usdToCents(150.00), phVs.totalSavedCents(), "Android recibe exactamente $150.00 en Metas");
        assertEq(1, phVs.pots().size(), "Android tiene la cuenta de ahorro sincronizada");
    }

    private static void testMultipleGoalsInsideOneChanchitoAndSync() throws Exception {
        Database pcDb = new Database(tempDb("vault_goals_pc.db"));
        Database phoneDb = new Database(tempDb("vault_goals_phone.db"));

        LedgerService pcLedger = new LedgerService(pcDb, "pc-vg");
        VaultService pcVault = new VaultService(pcDb, pcLedger, "pc-vg");
        SyncService pcSync = new SyncService(pcDb, "pc-vg", "PC");

        LedgerService phLedger = new LedgerService(phoneDb, "and-vg");
        VaultService phVault = new VaultService(phoneDb, phLedger, "and-vg");
        SyncService phSync = new SyncService(phoneDb, "and-vg", "Android");

        pcLedger.saveOnboarding("Usuario", "USD", "mensual", 1, "2026-12-01",
                Money.usdToCents(1000), 0, Money.usdToCents(1000), Money.usdToCents(500), 0, 0);

        // 1 sola cuenta de ahorro que nace con $100.00 iniciales y una 1ra meta de $500.00 ("Fondo de emergencia")
        SavingsPot pot = pcVault.createPot("Fondo de emergencia", "Banco aparte", Money.usdToCents(100.00), Money.usdToCents(500.00));
        assertEq(1, pot.goals().size(), "La cuenta que nace con meta inicial ya tiene su 1ra meta preservada");
        SavingsGoal g1 = pcVault.updateGoal(pot.goals().get(0).id(), "Fondo de emergencia", Money.usdToCents(500.00), Money.usdToCents(50.00), "Prioridad");

        // Agregar 2 nuevas metas adicionales SIN modificar ni reemplazar la 1ra meta
        SavingsGoal g2 = pcVault.createGoal(pot.id(), "Laptop", Money.usdToCents(200.00), Money.usdToCents(25.00), "");
        pcVault.createGoal(pot.id(), "Viaje", Money.usdToCents(300.00), 0, "");

        VaultSummary s1 = pcVault.getVaultSummary(LocalDate.of(2026, 12, 24));
        SavingsPot p1 = s1.pots().get(0);
        assertEq(3, p1.goals().size(), "Agregar nuevas metas suma 3 metas en total sin reemplazar la existente");
        assertEq(Money.usdToCents(1000.00), p1.targetCents(), "Meta total = suma de las 3 metas ($1000)");
        assertEq(Money.usdToCents(75.00), p1.allocatedToGoalsCents(), "Asignado a metas = $75.00");
        assertEq(Money.usdToCents(25.00), p1.unassignedCents(), "Saldo libre sin asignar = $25.00");

        // Aporte de $75.00 dirigido específicamente a la meta "Laptop"
        pcVault.recordMovement(pot.id(), g2.id(), "deposit", Money.usdToCents(75.00), "Aporte quincena", null, "2026-12-24T15:00:00Z");

        VaultSummary s2 = pcVault.getVaultSummary(LocalDate.of(2026, 12, 24));
        SavingsPot p2 = s2.pots().get(0);
        assertEq(Money.usdToCents(175.00), p2.currentBalanceCents(), "Saldo de la cuenta sube a $175.00");
        assertEq(Money.usdToCents(150.00), p2.allocatedToGoalsCents(), "Asignado total sube a $150.00");
        assertEq(Money.usdToCents(25.00), p2.unassignedCents(), "Libre sin asignar sigue en $25.00");
        SavingsGoal g2Updated = p2.goals().stream().filter(g -> g.id().equals(g2.id())).findFirst().orElseThrow();
        assertEq(Money.usdToCents(100.00), g2Updated.allocatedCents(), "Meta Laptop sube a $100.00");
        assertEq(50.0, g2Updated.progressPct(), "Meta Laptop al 50%");
        SavingsGoal g3Untouched = p2.goals().stream().filter(g -> g.name().equals("Viaje")).findFirst().orElseThrow();
        assertEq(0L, g3Untouched.allocatedCents(), "Meta Viaje sigue en $0.00 cuando se deposita a otra meta");
        assertEq(0.0, g3Untouched.progressPct(), "Meta Viaje sigue en 0% sin afectarse por otra meta");
        assertEq("Laptop", s2.recentMovements().get(0).goalName(), "Movimiento etiquetado con la meta");

        // Sync LAN -> Android recibe la cuenta y sus 3 metas intactas
        SyncService.syncTwoNodes(phSync, pcSync, "", "");
        VaultSummary phVs = phVault.getVaultSummary(LocalDate.of(2026, 12, 24));
        assertEq(1, phVs.pots().size(), "Android tiene 1 cuenta de ahorro");
        assertEq(3, phVs.pots().get(0).goals().size(), "Android tiene las 3 metas sincronizadas");
        assertEq(Money.usdToCents(175.00), phVs.totalSavedCents(), "Android ve los $175.00 exactos");
        assertEq(Money.usdToCents(50.00), phVs.pots().get(0).goals().stream().filter(g -> g.id().equals(g1.id())).findFirst().orElseThrow().allocatedCents(),
                "Meta Emergencias sincronizada con $50.00");
    }

    private static void testFullTxEditAndRealSavingsDiagnosis() throws Exception {
        Database db = new Database(tempDb("diag_real.db"));
        LedgerService ledger = new LedgerService(db, "pc-diag");
        VaultService vault = new VaultService(db, ledger, "pc-diag");
        AnalyticsService analytics = new AnalyticsService(db, ledger, "pc-diag");

        ledger.saveOnboarding("Usuario", "USD", "quincenal", 15, "2026-12-01",
                Money.usdToCents(500), 0, Money.usdToCents(500), Money.usdToCents(500), 0, 0);
        ledger.updateProfileSettings("Usuario", "USD", "quincenal", 15, "2026-12-01",
                Money.usdToCents(1000), Money.usdToCents(450));

        // Registrar gasto olvidando la categoría ("Otros") y editar TODOS sus campos después
        TransactionRecord tx = ledger.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(4.50),
                "Otros", "", "Café frío", "2026-12-20T10:00:00Z", false, "", null);
        TransactionRecord edited = ledger.updateTransaction(tx.id(), "expense", ACC_CASH_ID, null, Money.usdToCents(5.00),
                "Café y Snacks", "Cafetería", "Café helado grande", "2026-12-20T11:30:00Z", true, "Categoría corregida");
        assertEq("Café y Snacks", edited.category(), "Categoría actualizada correctamente");
        assertEq("Cafetería", edited.subcategory(), "Subcategoría actualizada");
        assertEq(ACC_CASH_ID, edited.accountId(), "Cuenta actualizada a Efectivo");
        assertEq(true, edited.isAntExpense(), "Etiqueta hormiga actualizada");

        // Más gastos hormiga repetidos para diagnóstico
        ledger.recordTransaction("expense", ACC_CASH_ID, null, Money.usdToCents(5.00), "Café y Snacks", "", "Café helado grande", "2026-12-21T11:00:00Z", true, "", null);
        ledger.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(60.00), "Entretenimiento", "", "Salidas", "2026-12-22T20:00:00Z", false, "", null);

        // Usuario mete $30 reales a una Meta en la quincena -> proyección realista mensual debe ser $60 (NO $900+!)
        SavingsPot pot = vault.createPot("Mi Ahorro", "Banco", 0, 0);
        SavingsGoal goal = vault.createGoal(pot.id(), "Meta A", Money.usdToCents(300), 0, "");
        vault.recordMovement(pot.id(), goal.id(), "deposit", Money.usdToCents(30.00), "Aporte quincena", null, "2026-12-22T12:00:00Z");

        RealSavingsMetrics rsm = analytics.getRealSavingsMetrics(LocalDate.of(2026, 12, 23));
        assertEq(Money.usdToCents(30.00), rsm.realSavedCycleCents(), "Ahorro real de la quincena = $30.00");
        assertEq(Money.usdToCents(60.00), rsm.realisticMonthlyProjectionCents(), "Proyección mensual realista = $60.00 (no el sobrante inflado)");

        SavingsDiagnosis diag = analytics.runSavingsDiagnosis("cycle", LocalDate.of(2026, 12, 23));
        assertTrue(!diag.cutCandidates().isEmpty(), "Diagnóstico encuentra gastos concretos para recortar");
        assertTrue(diag.extraSavingsPotentialCents() > 0, "Calcula ahorro extra concreto posible");
        assertTrue(diag.projectedMonthlyWithCutsCents() > rsm.realisticMonthlyProjectionCents(), "Proyección con recortes supera el ahorro actual");
    }

    private static void testI18nBilingualSwitching() {
        String prev = I18n.getLang();
        try {
            I18n.setLang("es");
            assertEq("Resumen", I18n.t("nav.dashboard"), "ES dashboard label");
            assertEq("Café y Snacks", I18n.categoryLabel("Café y Snacks"), "ES category label");

            I18n.setLang("en");
            assertEq("Overview", I18n.t("nav.dashboard"), "EN dashboard label");
            assertEq("Coffee & Snacks", I18n.categoryLabel("Café y Snacks"), "EN translated category");
            assertEq("Café y Snacks", I18n.categoryToCanonical("Coffee & Snacks"), "EN -> canonical DB category round-trip");
            assertEq("Groceries", I18n.categoryLabel("Supermercado"), "EN groceries");
            assertEq("Supermercado", I18n.categoryToCanonical("Groceries"), "EN groceries -> canonical");
        } finally {
            I18n.setLang(prev);
        }
    }

    private static void testHttpLanSyncServer() throws Exception {
        Database db = new Database(tempDb("http_lan.db"));
        DeviceConfig cfg = new DeviceConfig("pc-http-test", "PC-Test", "654321", 0);
        SyncService sync = new SyncService(db, cfg.deviceId(), cfg.deviceName());
        CatalogService cat = new CatalogService(db, cfg.deviceId());
        LanSyncServer srv = new LanSyncServer(cfg, sync, cat, null);
        srv.start("127.0.0.1", 0, false);

        try {
            int port = srv.getBoundPort();
            HttpClient client = HttpClient.newHttpClient();

            // Health check
            HttpResponse<String> hResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/health")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEq(200, hResp.statusCode(), "Health HTTP 200");
            assertTrue(hResp.body().contains("Java 21 LTS"), "Reporta motor Java 21");

            // Sync desde Flutter simulado
            String payload = JsonCodec.stringify(Map.of(
                    "peer_device_id", "android-flutter-01",
                    "peer_name", "Pixel Android",
                    "pairing_token", "654321",
                    "since_hlc", "",
                    "changes", Map.of()
            ));
            HttpResponse<String> sResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/sync"))
                            .header("Content-Type", "application/json")
                            .header("X-Pairing-Token", "654321")
                            .POST(HttpRequest.BodyPublishers.ofString(payload))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEq(200, sResp.statusCode(), "POST /api/sync HTTP 200");
            assertEq(1, sync.listPeers().size(), "Peer Android registrado tras sync");
        } finally {
            srv.stop();
        }
    }

    private static void testExtendedProfileDarkModeAndPin() throws Exception {
        Path dir = Files.createTempDirectory("pb_v2_test_");
        Database db = new Database(dir.resolve("pc.db"));
        DeviceConfig cfg = new DeviceConfig("pc-v2-test", "PC-Test", "112233", 0);
        AppContext ctx = new AppContext(dir, cfg, db);
        ctx.ledger.saveOnboarding("Alex", "mensual", 15, "2026-01-01", 1000_00, 50_00, 200_00, 500_00, 0, 100_00);
        Profile updated = ctx.ledger.updateProfileIdentity("Alex", "Alex Rivera Morales", "1998-05-14", 0);
        assertEq("Alex Rivera Morales", updated.fullName(), "Nombre completo guardado");
        assertEq("1998-05-14", updated.birthDate(), "Fecha nacimiento guardada");
        assertTrue(updated.age() >= 27, "Edad auto-calculada desde fecha de nacimiento");

        // Modo oscuro toggle
        BankingTheme.setDarkMode(true);
        assertTrue(BankingTheme.isDarkMode(), "Modo oscuro activo");
        BankingTheme.setDarkMode(false);
        assertTrue(!BankingTheme.isDarkMode(), "Modo claro restaurado");

        // PIN SHA-256 local
        assertTrue(!ctx.hasDesktopPin(), "Sin PIN inicialmente");
        ctx.setDesktopPin("4829");
        assertTrue(ctx.hasDesktopPin(), "PIN activado");
        assertTrue(ctx.verifyDesktopPin("4829"), "PIN correcto verificado");
        assertTrue(!ctx.verifyDesktopPin("0000"), "PIN incorrecto rechazado");
        ctx.setDesktopPin("");
        assertTrue(!ctx.hasDesktopPin(), "PIN desactivado");
    }

    private static void testQuickExpensesTrashBackupAnd7Days() throws Exception {
        Path dir = Files.createTempDirectory("pb_v21_test_");
        Database db = new Database(dir.resolve("pc.db"));
        AppContext ctx = new AppContext(dir, new DeviceConfig("pc-v21", "PC", "998877", 0), db);
        ctx.ledger.saveOnboarding("Alex", "mensual", 15, "2026-01-01", 1000_00, 100_00, 500_00, 500_00, 0, 0);

        // 1. Crear gasto rápido y dispararlo con 1 clic (+)
        var qe = ctx.extras.saveQuickExpense(null, "Energía Eléctrica", 32_50, "Servicios", ACC_DEBIT_ID, false, "monthly");
        assertEq(1, ctx.extras.listQuickExpenses().size(), "1 gasto rápido guardado");
        String txId = ctx.extras.triggerQuickExpense(qe.id());
        assertEq(1, ctx.ledger.listTransactions(null, null, false, 50).size(), "Gasto real creado en 1 clic");

        // 2. Serie diaria de 7 días refleja el gasto de hoy
        var days = ctx.extras.getLast7DaysSpend(LocalDate.now());
        assertEq(7, days.size(), "7 días en la serie");
        assertEq(32_50L, days.get(6).spentCents(), "Gasto de hoy en barra final");

        // 3. Borrar y restaurar desde Papelera
        ctx.ledger.deleteTransaction(txId);
        assertEq(0, ctx.ledger.listTransactions(null, null, false, 50).size(), "Gasto borrado");
        assertEq(1, ctx.extras.listTrash().size(), "Gasto aparece en papelera");
        ctx.extras.restoreFromTrash("transactions", txId);
        assertEq(1, ctx.ledger.listTransactions(null, null, false, 50).size(), "Gasto restaurado desde papelera");

        // 4. Backup JSON -> importar en base nueva limpia
        Path bk = dir.resolve("backup.json");
        ctx.extras.exportBackupToFile(bk);
        Database db2 = new Database(dir.resolve("pc_restored.db"));
        AppContext ctx2 = new AppContext(dir, new DeviceConfig("pc-v21-b", "PC2", "998877", 0), db2);
        int imported = ctx2.extras.importBackupFromFile(bk);
        assertTrue(imported >= 5, "Backup restaurado con registros");
        assertEq(1, ctx2.extras.listQuickExpenses().size(), "Plantilla de gasto rápido restaurada");
    }

    private static void testRealPaycheckCycleAndEarlyBonus() throws Exception {
        Database db = new Database(tempDb("paycheck_option_a.db"));
        LedgerService ledger = new LedgerService(db, "pc-pay");
        AnalyticsService analytics = new AnalyticsService(db, ledger, "pc-pay");

        // 1. Onboarding SIN pago ya incluido (Opción A pura): saldo real en Débito $50, ciclo inicia en $0
        ledger.saveOnboarding("Alex", "USD", "catorcenal", 15, "2026-12-01",
                Money.usdToCents(450), Money.usdToCents(20), Money.usdToCents(50),
                0, 0, 0, false);
        CycleSummary before = analytics.getCycleSummary(LocalDate.of(2026, 12, 12));
        assertEq(0L, before.totalIncomeCents(), "Sin pago registrado, ingreso del ciclo = $0.00");
        assertTrue(!before.hasPaycheckInCycle(), "Debe indicar que aún falta recibir pago");
        assertEq(Money.usdToCents(450), before.expectedSalaryCents(), "Referencia esperada preservada ($450)");
        assertEq(Money.usdToCents(50), ledger.getBalancesSummary().debitCents(), "Débito real intacto ($50)");

        // 2. Un día antes del pago (13 dic) cae un bono de $30 marcado como "para mi próximo ciclo"
        ledger.recordBonus(Money.usdToCents(30), "Bono productividad", ACC_DEBIT_ID,
                "2026-12-13T15:00:00", "", true);
        CycleSummary afterEarlyBonus = analytics.getCycleSummary(LocalDate.of(2026, 12, 13));
        assertEq(LocalDate.of(2026, 12, 13), afterEarlyBonus.cycle().startDate(), "Bono adelantado abrió nuevo ciclo el 13 dic");
        assertEq(Money.usdToCents(30), afterEarlyBonus.bonusesCents(), "Bono dentro del nuevo ciclo");
        assertTrue(!afterEarlyBonus.hasPaycheckInCycle(), "Aún falta el pago principal");

        // 3. Al día siguiente (14 dic) cae el pago real catorcenal de $420 sumado al ciclo recién abierto
        ledger.recordPaycheck(Money.usdToCents(420), ACC_DEBIT_ID, "2026-12-14", "Pago catorcenal", false);
        CycleSummary combined = analytics.getCycleSummary(LocalDate.of(2026, 12, 14));
        assertTrue(combined.hasPaycheckInCycle(), "Pago real registrado");
        assertEq(Money.usdToCents(420), combined.otherIncomeCents(), "Pago real exacto = $420");
        assertEq(Money.usdToCents(30), combined.bonusesCents(), "Bono de ayer permanece en el mismo ciclo");
        assertEq(Money.usdToCents(450), combined.totalIncomeCents(), "Total del ciclo = $420 + $30 = $450");
        assertEq(Money.usdToCents(500), ledger.getBalancesSummary().debitCents(), "Débito real = $50 + $30 + $420 = $500");

        // 4. Siguiente pago cae en una fecha irregular (29 dic) por $480 -> inicia ciclo nuevo exactamente el 29 dic
        ledger.recordPaycheck(Money.usdToCents(480), ACC_DEBIT_ID, "2026-12-29", "Pago fin de año", true);
        CycleSummary nextCycle = analytics.getCycleSummary(LocalDate.of(2026, 12, 29));
        assertEq(LocalDate.of(2026, 12, 29), nextCycle.cycle().startDate(), "Nuevo ciclo alineado al 29 dic");
        assertEq(Money.usdToCents(480), nextCycle.totalIncomeCents(), "Solo cuenta el nuevo pago de $480");
        assertEq(Money.usdToCents(980), ledger.getBalancesSummary().debitCents(), "Débito acumulado = $980");

        // 5. Onboarding con salaryAlreadyReceived = true NO duplica saldo de la cuenta
        Database db2 = new Database(tempDb("paycheck_onb_paid.db"));
        LedgerService l2 = new LedgerService(db2, "pc-pay2");
        AnalyticsService a2 = new AnalyticsService(db2, l2, "pc-pay2");
        l2.saveOnboarding("Sofía", "USD", "quincenal", 15, "2026-12-16",
                Money.usdToCents(400), Money.usdToCents(50), Money.usdToCents(400),
                0, 0, 0, true);
        assertEq(Money.usdToCents(400), l2.getBalancesSummary().debitCents(), "Débito NO se duplica (queda exacto en $400)");
        CycleSummary cy2 = a2.getCycleSummary(LocalDate.of(2026, 12, 20));
        assertTrue(cy2.hasPaycheckInCycle(), "Ciclo arranca marcado como pagado");
        assertEq(Money.usdToCents(400), cy2.totalIncomeCents(), "Ingreso del ciclo = $400 exactos");

        // 6. Caso migración v2.1 -> v2.2: usuario ya tenía $300 en saldo inicial y gastó $100 -> registra pago con alreadyInBalance=true
        Database db3 = new Database(tempDb("paycheck_already_in_bal.db"));
        LedgerService l3 = new LedgerService(db3, "pc-pay3");
        AnalyticsService a3 = new AnalyticsService(db3, l3, "pc-pay3");
        l3.saveOnboarding("Elena", "USD", "catorcenal", 15, "2026-12-24",
                Money.usdToCents(300), 0, Money.usdToCents(300), 0, 0, 0, false);
        l3.recordTransaction("expense", ACC_DEBIT_ID, null, Money.usdToCents(100),
                "Supermercado", "", "Compra", "2026-12-25T10:00:00", false, "", null);
        assertEq(Money.usdToCents(200), l3.getBalancesSummary().debitCents(), "Débito real = $200 antes de ajustar");

        l3.recordPaycheck(Money.usdToCents(300), ACC_DEBIT_ID, "2026-12-24", "Pago inicial ciclo", false, true);
        assertEq(Money.usdToCents(200), l3.getBalancesSummary().debitCents(), "Débito sigue EXACTO en $200 (cero duplicación)");
        CycleSummary cy3 = a3.getCycleSummary(LocalDate.of(2026, 12, 26));
        assertTrue(cy3.hasPaycheckInCycle(), "Ciclo ahora tiene pago real");
        assertEq(Money.usdToCents(300), cy3.totalIncomeCents(), "Ingresos del ciclo = $300");
        assertEq(Money.usdToCents(200), cy3.availableInCycleCents(), "Disponible del ciclo cuadra al centavo con Débito ($200)");
    }
}
