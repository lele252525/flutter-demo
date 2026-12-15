/*
 * Tradotto da ERPNext (erpnext/stock/tests/test_valuation.py: TestFIFOValuation,
 * TestLIFOValuation). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in JUnit 5;
 * i test "hypothesis" diventano prove con numeri casuali a seme fisso.
 */
package it.appnegozi.shop.erp.stock;

import it.appnegozi.shop.erp.stock.valuation.BinWiseValuation;
import it.appnegozi.shop.erp.stock.valuation.FifoValuation;
import it.appnegozi.shop.erp.stock.valuation.LifoValuation;
import it.appnegozi.shop.erp.stock.valuation.StockBin;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import static it.appnegozi.shop.erp.stock.valuation.BinWiseValuation.roundOffIfNearZero;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Le stesse prove di ERPNext sulla valorizzazione FIFO e LIFO. */
class ValuationTest {

    /** [[q, r], ...] come in Python. */
    static List<StockBin> bins(double[]... values) {
        List<StockBin> list = new ArrayList<>();
        for (double[] v : values) {
            list.add(new StockBin(v[0], v[1]));
        }
        return list;
    }

    static double[] b(double qty, double rate) {
        return new double[]{qty, rate};
    }

    static void assertTotalQty(BinWiseValuation v, double qty) {
        double total = v.state().stream().mapToDouble(StockBin::qty).sum();
        assertEquals(qty, total, 1e-4, () -> "coda: " + v);
    }

    static void assertTotalValue(BinWiseValuation v, double value) {
        double total = v.state().stream().mapToDouble(x -> x.qty() * x.rate()).sum();
        assertEquals(value, total, 1e-2, () -> "coda: " + v);
    }

    @Nested
    class Fifo {

        FifoValuation queue = new FifoValuation(new ArrayList<>());

        @Test
        void aggiuntaSemplice() {
            queue.addStock(1, 10);
            assertTotalQty(queue, 1);
        }

        @Test
        void prelievoSemplice() {
            queue.addStock(1, 10);
            queue.removeStock(1);
            assertTotalQty(queue, 0);
        }

        @Test
        void stessoCostoSiUnisce() {
            queue.addStock(1, 10);
            queue.addStock(1, 10);
            assertEquals(bins(b(2, 10)), queue.state());
        }

        @Test
        void giacenzaNegativaTieneIlCosto() {
            queue = new FifoValuation(bins(b(-5, 100)));
            queue.addStock(1, 10);
            assertEquals(bins(b(-4, 100)), queue.state());
        }

        @Test
        void giacenzaTornataPositivaPrendeIlNuovoCosto() {
            queue = new FifoValuation(bins(b(-5, 100)));
            queue.addStock(6, 10);
            assertEquals(bins(b(1, 10)), queue.state());
        }

        @Test
        void giacenzaNegativa() {
            queue.removeStock(1, 5, null, false);
            assertEquals(bins(b(-1, 5)), queue.state());
            queue.removeStock(1);
            assertTotalQty(queue, -2);
            assertEquals(bins(b(-2, 5)), queue.state());
            queue.addStock(2, 10);
            assertTotalQty(queue, 0);
            assertTotalValue(queue, 0);
        }

        @Test
        void prelievoAlCostoIndicato() {
            queue.addStock(1, 10);
            queue.addStock(1, 20);
            queue.removeStock(1, 20, null, false);
            assertEquals(bins(b(1, 10)), queue.state());
        }

        @Test
        void costoConfrontatoAllaPrecisioneDelDatabase() {
            queue = new FifoValuation(bins(b(1, 0.61), b(2, 1025.0 / 1024), b(1, 1.000976563)));
            assertEquals(bins(b(1, 1025.0 / 1024)), queue.removeStock(1, 1.000976563, null, false));
            assertEquals(bins(b(1, 0.61), b(1, 1025.0 / 1024), b(1, 1.000976563)), queue.state());
        }

        @Test
        void ilNonoDecimaleResta() {
            queue = new FifoValuation(bins(b(1, 0.61), b(1, 0.763600001)));
            assertEquals(bins(b(1, 0.61)), queue.removeStock(1, 0.7636, null, false));
            assertEquals(bins(b(1, 0.763600001)), queue.state());
        }

        @Test
        void resoAFornitoreAllaPrecisioneDelDatabase() {
            queue = new FifoValuation(bins(b(1, 0.61), b(1, 286.35 / 375)));
            assertEquals(bins(b(1, 286.35 / 375)), queue.removeStock(1, 0.7636, null, true));
            assertEquals(bins(b(1, 0.61)), queue.state());
        }

        @Test
        void prelievoDaPiuMucchi() {
            queue.addStock(1, 10);
            queue.addStock(2, 20);
            queue.addStock(1, 20);
            queue.addStock(5, 20);
            queue.removeStock(4);
            assertEquals(bins(b(5, 20)), queue.state());
        }

        @Test
        void prelievoDaPiuMucchiAlCostoIndicato() {
            queue.addStock(1, 10);
            queue.addStock(2, 20);
            queue.addStock(1, 20);
            queue.addStock(5, 20);
            queue.removeStock(3, 20, null, false);
            assertEquals(bins(b(1, 10), b(5, 20)), queue.state());
        }

        @Test
        void costoSconosciuto() {
            queue.addStock(1, 1);
            queue.addStock(1, 2);
            queue.addStock(1, 3);
            queue.addStock(1, 4);
            assertTotalValue(queue, 10);
            queue.removeStock(3, 1, null, false);
            assertEquals(bins(b(1, 4)), queue.state());
        }

        @Test
        void arrotondamento() {
            queue.addStock(1.0, 1.0);
            queue.removeStock(1.0 - 1e-9);
            assertTotalQty(queue, 0);
        }

        @Test
        void azzeraVicinoAZero() {
            assertEquals(0, roundOffIfNearZero(0));
            assertEquals(1, roundOffIfNearZero(1));
            assertEquals(-1, roundOffIfNearZero(-1));
            assertEquals(0, roundOffIfNearZero(-1e-8));
            assertEquals(0, roundOffIfNearZero(1e-8));
        }

        @Test
        void quantitaConNumeriCasuali() {
            quantityProperty(FifoValuation::new);
        }

        @Test
        void quantitaEValoreSenzaNegativi() {
            quantityAndValueProperty(FifoValuation::new, 0);
        }

        @Test
        void quantitaEValoreConCostoDiUscita() {
            quantityAndValueProperty(FifoValuation::new, 123.45);
        }
    }

    @Nested
    class Lifo {

        LifoValuation stack = new LifoValuation(new ArrayList<>());

        @Test
        void aggiuntaSemplice() {
            stack.addStock(1, 10);
            assertTotalQty(stack, 1);
        }

        @Test
        void stessoCostoSiUnisce() {
            stack.addStock(1, 10);
            stack.addStock(1, 10);
            assertEquals(bins(b(2, 10)), stack.state());
        }

        @Test
        void prelievoSemplice() {
            stack.addStock(1, 10);
            stack.removeStock(1);
            assertTotalQty(stack, 0);
        }

        @Test
        void giacenzaNegativaTieneIlCosto() {
            stack = new LifoValuation(bins(b(-5, 100)));
            stack.addStock(1, 10);
            assertEquals(bins(b(-4, 100)), stack.state());
        }

        @Test
        void giacenzaTornataPositivaPrendeIlNuovoCosto() {
            stack = new LifoValuation(bins(b(-5, 100)));
            stack.addStock(6, 10);
            assertEquals(bins(b(1, 10)), stack.state());
        }

        @Test
        void arrotondamento() {
            stack.addStock(1.0, 1.0);
            stack.removeStock(1.0 - 1e-9);
            assertTotalQty(stack, 0);
        }

        @Test
        void esceLUltimoEntrato() {
            stack.addStock(10, 10);
            stack.addStock(10, 20);
            assertEquals(bins(b(10, 20), b(5, 10)), stack.removeStock(15));
            assertTotalQty(stack, 5);
        }

        @Test
        void costoConsideratoSoloPerIResiAFornitore() {
            stack = new LifoValuation(bins(b(10, 150), b(5, 100), b(5, 200)));
            assertEquals(bins(b(5, 200), b(5, 100)), stack.removeStock(10, 150, null, false));

            stack = new LifoValuation(bins(b(10, 150), b(5, 100), b(5, 200)));
            assertEquals(bins(b(5, 100)), stack.removeStock(5, 100, null, true));
            assertEquals(bins(b(10, 150), b(5, 200)), stack.state());
        }

        @Test
        void resoAFornitoreAllaPrecisioneDelDatabase() {
            stack = new LifoValuation(bins(b(3, 100.0 / 3), b(10, 50)));
            assertEquals(bins(b(3, 100.0 / 3)), stack.removeStock(3, 33.333333333, null, true));
            assertEquals(bins(b(10, 50)), stack.state());
        }

        @Test
        void sottoZero() {
            stack.addStock(10, 10);
            stack.addStock(10, 20);
            assertEquals(bins(b(10, 20), b(10, 10), b(5, 10)), stack.removeStock(25));
            assertTotalQty(stack, -5);
        }

        @Test
        void prelieviMultipli() {
            stack.addStock(1, 1);
            stack.addStock(2, 2);
            assertEquals(bins(b(1, 2)), stack.removeStock(1));
            stack.addStock(3, 3);
            assertEquals(bins(b(3, 3), b(1, 2)), stack.removeStock(4));
            stack.addStock(4, 4);
            assertEquals(bins(b(4, 4), b(1, 1)), stack.removeStock(5));
            stack.addStock(5, 5);
            assertEquals(bins(b(5, 5)), stack.removeStock(5));
        }

        @Test
        void quantitaConNumeriCasuali() {
            quantityProperty(LifoValuation::new);
        }

        @Test
        void quantitaEValoreSenzaNegativi() {
            quantityAndValueProperty(LifoValuation::new, 0);
        }
    }

    // ---------- Al posto di hypothesis: 200 sequenze casuali da 10-50 movimenti ----------

    /** Sequenza come stock_queue_generator: quantità tra -1e6 e 1e6, costi tra 1 e 1e6. */
    static List<double[]> randomMoves(Random random) {
        int size = 10 + random.nextInt(41);
        List<double[]> moves = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            moves.add(new double[]{-1e6 + random.nextDouble() * 2e6, 1 + random.nextDouble() * (1e6 - 1)});
        }
        return moves;
    }

    static void quantityProperty(Function<List<StockBin>, BinWiseValuation> factory) {
        Random random = new Random(42);
        for (int run = 0; run < 200; run++) {
            BinWiseValuation v = factory.apply(new ArrayList<>());
            double totalQty = 0;
            for (double[] move : randomMoves(random)) {
                double qty = move[0];
                if (roundOffIfNearZero(qty) == 0) continue;
                if (qty > 0) {
                    v.addStock(qty, move[1]);
                    totalQty += qty;
                } else {
                    double out = Math.abs(qty);
                    double consumed = v.removeStock(out).stream().mapToDouble(StockBin::qty).sum();
                    assertEquals(out, consumed, 1e-7 * Math.max(1, out), "consumo errato");
                    totalQty -= out;
                }
                assertTotalQty(v, totalQty);
            }
        }
    }

    static void quantityAndValueProperty(Function<List<StockBin>, BinWiseValuation> factory, double outgoingRate) {
        Random random = new Random(7);
        for (int run = 0; run < 200; run++) {
            BinWiseValuation v = factory.apply(new ArrayList<>());
            double totalQty = 0;
            double totalValue = 0;
            for (double[] move : randomMoves(random)) {
                double qty = move[0];
                // niente giacenze negative
                if (roundOffIfNearZero(qty) == 0 || totalQty + qty < 0 || Math.abs(qty) < 0.1) continue;
                if (qty > 0) {
                    v.addStock(qty, move[1]);
                    totalQty += qty;
                    totalValue += qty * move[1];
                } else {
                    double out = Math.abs(qty);
                    List<StockBin> consumed = v.removeStock(out, outgoingRate, null, false);
                    assertEquals(out, consumed.stream().mapToDouble(StockBin::qty).sum(), 1e-7 * Math.max(1, out));
                    totalQty -= out;
                    totalValue -= consumed.stream().mapToDouble(x -> x.qty() * x.rate()).sum();
                }
                double qtyNow = v.state().stream().mapToDouble(StockBin::qty).sum();
                double valueNow = v.state().stream().mapToDouble(x -> x.qty() * x.rate()).sum();
                assertEquals(totalQty, qtyNow, 1e-4 * Math.max(1, Math.abs(totalQty)));
                assertEquals(totalValue, valueNow, 1e-2 * Math.max(1, Math.abs(totalValue) / 1e6));
            }
        }
    }
}
