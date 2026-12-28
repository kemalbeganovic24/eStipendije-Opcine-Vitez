package org.example.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

final class BalancedAssignmentPlanner {
    record Allocation(long applicationId, long reviewerId) {}

    private BalancedAssignmentPlanner() {}

    /** Grupe po opterećenju: nasumičan odabir iz najmanje opterećene grupe. */
    static List<Allocation> plan(List<Long> applications, Map<Long, Integer> existingLoads, Random random) {
        if (applications.isEmpty()) return List.of();
        if (existingLoads.isEmpty()) throw new IllegalArgumentException("Nema aktivnih članova komisije.");

        var buckets = new TreeMap<Integer, ArrayList<Long>>();
        existingLoads.forEach((id, load) -> buckets.computeIfAbsent(load, ignored -> new ArrayList<>()).add(id));
        var shuffled = new ArrayList<>(applications);
        Collections.shuffle(shuffled, random);
        var result = new ArrayList<Allocation>(shuffled.size());
        for (long application : shuffled) {
            var first = buckets.firstEntry();
            int load = first.getKey();
            var tied = first.getValue();
            int index = random.nextInt(tied.size());
            long reviewer = tied.get(index);
            // Swap-removal izbjegava linearno pomjeranje elemenata.
            tied.set(index, tied.get(tied.size() - 1));
            tied.remove(tied.size() - 1);
            if (tied.isEmpty()) buckets.pollFirstEntry();
            buckets.computeIfAbsent(load + 1, ignored -> new ArrayList<>()).add(reviewer);
            result.add(new Allocation(application, reviewer));
        }
        return List.copyOf(result);
    }
}
