package vn.t3tarot.api.reading.stats.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import vn.t3tarot.api.reading.stats.dto.response.TopicShareResponse;
import vn.t3tarot.api.reading.stats.entity.TopicCount;
import vn.t3tarot.api.reading.stats.policy.StatsPolicy;

final class TopicShareCalculator {

    private static final Comparator<TopicCount> RANKING =
            Comparator.comparingLong(TopicCount::count).reversed().thenComparing(TopicCount::topic);

    private TopicShareCalculator() {
    }

    static List<TopicShareResponse> calculate(List<TopicCount> topicCounts) {
        if (topicCounts.isEmpty()) {
            return List.of();
        }
        List<TopicCount> ranked = topicCounts.stream().sorted(RANKING).toList();
        List<TopicCount> entries = new ArrayList<>(ranked.subList(0, Math.min(StatsPolicy.TOP_TOPIC_LIMIT, ranked.size())));
        long otherCount = ranked.stream().skip(StatsPolicy.TOP_TOPIC_LIMIT).mapToLong(TopicCount::count).sum();
        if (otherCount > 0) {
            entries.add(new TopicCount(StatsPolicy.OTHER_TOPIC, otherCount));
        }
        int[] percents = largestRemainderPercents(entries);
        return IntStream.range(0, entries.size())
                .mapToObj(index -> new TopicShareResponse(entries.get(index).topic(), percents[index]))
                .toList();
    }

    private static int[] largestRemainderPercents(List<TopicCount> entries) {
        long total = entries.stream().mapToLong(TopicCount::count).sum();
        int[] percents = new int[entries.size()];
        long[] remainders = new long[entries.size()];
        int assigned = 0;
        for (int index = 0; index < entries.size(); index++) {
            long scaled = entries.get(index).count() * StatsPolicy.PERCENT_TOTAL;
            percents[index] = (int) (scaled / total);
            remainders[index] = scaled % total;
            assigned += percents[index];
        }
        List<Integer> byRemainder = IntStream.range(0, entries.size())
                .boxed()
                .sorted(Comparator.comparingLong((Integer index) -> remainders[index]).reversed()
                        .thenComparingInt(index -> index))
                .toList();
        for (int rank = 0; rank < StatsPolicy.PERCENT_TOTAL - assigned; rank++) {
            percents[byRemainder.get(rank)]++;
        }
        return percents;
    }
}
