package forge.item.generation;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import forge.card.CardMockTestCase;
import forge.card.CardRarity;
import forge.card.PrintSheet;
import forge.item.PaperCard;
import forge.item.SealedTemplate;
import forge.item.SealedTemplateWithSlots;
import forge.model.FModel;

/**
 * Checks the Reality Fracture play booster against the contents Wizards published:
 * <a href="https://magic.wizards.com/en/news/feature/collecting-reality-fracture">Collecting Reality Fracture</a>.
 */
public class RealityFractureBoosterTest extends CardMockTestCase {
    private static final int PACKS = 20000;

    /** Collector number of each echoed card to the collector number of the other card of its pair. */
    private Map<Integer, Integer> partners;

    @BeforeMethod
    public void setupBooster() {
        BoosterGenerator.clearCachedSheets();
        partners = new HashMap<>();
        for (PrintSheet sheet : FModel.getMagicDb().getPrintSheets()) {
            if (!sheet.getName().startsWith("FRA pair ")) {
                continue;
            }
            List<PaperCard> pair = sheet.toFlatList();
            assertEquals(pair.size(), 2, sheet.getName());
            assertEquals(pair.get(0).getRarity(), pair.get(1).getRarity(), sheet.getName());
            partners.put(number(pair.get(0)), number(pair.get(1)));
            partners.put(number(pair.get(1)), number(pair.get(0)));
        }
    }

    private static int number(PaperCard card) {
        return Integer.parseInt(card.getCollectorNumber());
    }

    private static boolean isEchoed(PaperCard card) {
        int number = number(card);
        return card.getEdition().equals("FRA") && (number >= 195 && number <= 280 || number >= 291 && number <= 320);
    }

    /** A misspelled line in a sheet is dropped without an error, so compare the sheet sizes. */
    @Test
    public void everyCardOfTheSheetsIsFound() {
        assertEquals(partners.size(), 86 + 30);
        Map<String, Integer> sizes = Map.of("play uncommon", 43 + 5, "play rare mythic", 50 + 20 + 13 + 25 + 18 + 5,
                "play foil", 71 + 109 + 64 + 26 + 30 + 25 + 23 + 5, "echoed third", 86 + 30, "special guests", 10,
                "dual basic", 10, "basic frame", 10, "tower", 15);
        for (Map.Entry<String, Integer> entry : sizes.entrySet()) {
            PrintSheet sheet = FModel.getMagicDb().getPrintSheets().get("FRA " + entry.getKey());
            assertNotNull(sheet, entry.getKey());
            assertEquals(sheet.toFlatList().stream().distinct().count(), (long) entry.getValue(), entry.getKey());
        }
    }

    @DataProvider
    public Object[][] boosters() {
        // the Alchemy booster is the play booster plus an Alchemy card
        return new Object[][] {{"FRA", 14}, {"YFRA", 15}};
    }

    @Test(dataProvider = "boosters")
    public void everyBoosterHasOneEchoedPairAndAThirdEchoedCard(String code, int size) {
        SealedTemplate template = FModel.getMagicDb().getBoosters().get(code);
        Map<CardRarity, Integer> echoedRarities = new HashMap<>();
        for (int i = 0; i < PACKS; i++) {
            List<PaperCard> booster = BoosterGenerator.getBoosterPack(template);
            assertEquals(booster.size(), size);
            assertTrue(booster.stream().filter(PaperCard::isFoil).count() >= 1);

            List<PaperCard> echoed = new ArrayList<>();
            for (PaperCard card : booster) {
                // echoed cards are only foil in the foil slot, which has nothing to do with the pair
                if (isEchoed(card) && !card.isFoil()) {
                    echoed.add(card);
                    echoedRarities.merge(card.getRarity(), 1, Integer::sum);
                }
            }
            assertEquals(echoed.size(), 3, booster.toString());
            assertEquals(echoed.stream().map(PaperCard::getName).distinct().count(), 3L, echoed.toString());
            long paired = echoed.stream()
                    .filter(c -> echoed.stream().anyMatch(o -> partners.get(number(c)) == number(o))).count();
            assertEquals(paired, 2L, echoed.toString());
        }
        // both frames together, from the published odds
        assertShare(echoedRarities, CardRarity.Uncommon, 0.906);
        assertShare(echoedRarities, CardRarity.Rare, 0.077);
        assertShare(echoedRarities, CardRarity.MythicRare, 0.0165);
    }

    private static void assertShare(Map<CardRarity, Integer> counts, CardRarity rarity, double expected) {
        double cards = PACKS * 3;
        // 6 standard deviations, with PACKS as the sample size because the cards of a pair are not independent
        double tolerance = 6 * Math.sqrt(expected * (1 - expected) / PACKS);
        assertEquals(counts.getOrDefault(rarity, 0) / cards, expected, tolerance, rarity.toString());
    }

    /** Fails if the count of a slot in Booster= is not the size of the whole sheets it deals. */
    @Test
    public void slotCountsMatchTheCardsDealt() {
        int checked = 0;
        for (SealedTemplate template : FModel.getMagicDb().getBoosters()) {
            if (!(template instanceof SealedTemplateWithSlots)) {
                continue;
            }
            for (int i = 0; i < 200; i++) {
                assertEquals(BoosterGenerator.getBoosterPack(template).size(), template.getNumberOfCardsExpected(),
                        template.getEdition());
            }
            checked++;
        }
        assertTrue(checked > 1);
    }
}
