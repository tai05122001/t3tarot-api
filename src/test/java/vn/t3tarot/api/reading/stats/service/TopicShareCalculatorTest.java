package vn.t3tarot.api.reading.stats.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.reading.stats.dto.response.TopicShareResponse;
import vn.t3tarot.api.reading.stats.entity.TopicCount;

class TopicShareCalculatorTest {

    private static List<TopicShareResponse> calculate(TopicCount... counts) {
        return TopicShareCalculator.calculate(List.of(counts));
    }

    private static int sumOf(List<TopicShareResponse> shares) {
        return shares.stream().mapToInt(TopicShareResponse::percent).sum();
    }

    @Nested
    class WithFewTopics {

        @Test
        void returnsAnEmptyListWithoutSpreads() {
            assertThat(TopicShareCalculator.calculate(List.of())).isEmpty();
        }

        @Test
        void givesAllToTheOnlyTopic() {
            assertThat(calculate(new TopicCount("LOVE", 7)))
                    .containsExactly(new TopicShareResponse("LOVE", 100));
        }

        @Test
        void splitsEvenlyWhenTheCountsAreEqual() {
            assertThat(calculate(new TopicCount("CAREER", 1), new TopicCount("LOVE", 1)))
                    .containsExactly(new TopicShareResponse("CAREER", 50), new TopicShareResponse("LOVE", 50));
        }

        @Test
        void givesTheExtraPercentToTheFirstTopicWhenThreeEqualCountsLeaveOneSpare() {
            assertThat(calculate(new TopicCount("CAREER", 1), new TopicCount("LOVE", 1), new TopicCount("SELF", 1)))
                    .containsExactly(
                            new TopicShareResponse("CAREER", 34),
                            new TopicShareResponse("LOVE", 33),
                            new TopicShareResponse("SELF", 33));
        }

        @Test
        void usesTheLargestRemainderRatherThanRounding() {
            assertThat(calculate(new TopicCount("LOVE", 5), new TopicCount("CAREER", 3), new TopicCount("SELF", 3)))
                    .containsExactly(
                            new TopicShareResponse("LOVE", 46),
                            new TopicShareResponse("CAREER", 27),
                            new TopicShareResponse("SELF", 27));
        }

        @Test
        void neverAddsOtherWithThreeTopicsOrFewer() {
            List<TopicShareResponse> shares =
                    calculate(new TopicCount("LOVE", 4), new TopicCount("CAREER", 2), new TopicCount("SELF", 1));

            assertThat(shares).extracting(TopicShareResponse::topic).containsExactly("LOVE", "CAREER", "SELF");
            assertThat(sumOf(shares)).isEqualTo(100);
        }

        @Test
        void ordersByCountDescendingThenTopicAscendingWhateverTheInputOrder() {
            List<TopicShareResponse> shares = calculate(
                    new TopicCount("SELF", 2), new TopicCount("LOVE", 5), new TopicCount("CAREER", 2));

            assertThat(shares).extracting(TopicShareResponse::topic).containsExactly("LOVE", "CAREER", "SELF");
        }
    }

    @Nested
    class WithMoreThanThreeTopics {

        @Test
        void mergesTheRestIntoOtherAfterTheTopThree() {
            List<TopicShareResponse> shares = calculate(
                    new TopicCount("LOVE", 40),
                    new TopicCount("CAREER", 30),
                    new TopicCount("FINANCE", 20),
                    new TopicCount("SELF", 7),
                    new TopicCount("GENERAL", 3));

            assertThat(shares)
                    .containsExactly(
                            new TopicShareResponse("LOVE", 40),
                            new TopicShareResponse("CAREER", 30),
                            new TopicShareResponse("FINANCE", 20),
                            new TopicShareResponse("OTHER", 10));
        }

        @Test
        void putsOtherLastEvenWhenItIsTheBiggestShare() {
            List<TopicShareResponse> shares = calculate(
                    new TopicCount("LOVE", 1),
                    new TopicCount("CAREER", 1),
                    new TopicCount("FINANCE", 1),
                    new TopicCount("SELF", 1),
                    new TopicCount("GENERAL", 1),
                    new TopicCount("FAMILY_RELATIONSHIPS", 1));

            assertThat(shares).extracting(TopicShareResponse::topic)
                    .containsExactly("CAREER", "FAMILY_RELATIONSHIPS", "FINANCE", "OTHER");
            assertThat(shares).extracting(TopicShareResponse::percent).containsExactly(17, 17, 16, 50);
        }

        @Test
        void breaksTiesForTheLastTopThreeSlotByTopicName() {
            List<TopicShareResponse> shares = calculate(
                    new TopicCount("LOVE", 9),
                    new TopicCount("SELF", 2),
                    new TopicCount("CAREER", 2),
                    new TopicCount("FINANCE", 2),
                    new TopicCount("GENERAL", 2));

            assertThat(shares).extracting(TopicShareResponse::topic)
                    .containsExactly("LOVE", "CAREER", "FINANCE", "OTHER");
        }
    }

    @Test
    void alwaysAddsUpToOneHundredWithWholePercents() {
        Random random = new Random(20261214L);
        String[] topics = {"CAREER", "FAMILY_RELATIONSHIPS", "FINANCE", "GENERAL", "LOVE", "SELF"};
        for (int round = 0; round < 2000; round++) {
            List<TopicCount> counts = new ArrayList<>();
            for (String topic : topics) {
                if (random.nextInt(3) > 0) {
                    counts.add(new TopicCount(topic, 1 + random.nextInt(50)));
                }
            }
            if (counts.isEmpty()) {
                continue;
            }

            List<TopicShareResponse> shares = TopicShareCalculator.calculate(counts);

            assertThat(sumOf(shares)).as("counts %s", counts).isEqualTo(100);
            assertThat(shares).extracting(TopicShareResponse::percent).allMatch(percent -> percent >= 0);
            assertThat(shares.size()).isLessThanOrEqualTo(4);
        }
    }
}
