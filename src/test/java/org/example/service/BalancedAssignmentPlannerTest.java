package org.example.service;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

class BalancedAssignmentPlannerTest {
    @Test void balancesThousandsOfApplicationsWithoutDuplicates() {
        var ids = LongStream.rangeClosed(1, 10003).boxed().toList();
        var initial = Map.of(1L, 0, 2L, 0, 3L, 0);
        var plan = BalancedAssignmentPlanner.plan(ids, initial, new Random(42));
        assertEquals(ids.size(), plan.size());
        assertEquals(new HashSet<>(ids), new HashSet<>(plan.stream()
                .map(BalancedAssignmentPlanner.Allocation::applicationId).toList()));
        var totals = totals(initial, plan);
        assertEquals(1, gap(totals));
    }

    @Test void catchesUpExistingWorkloadWithoutMovingPreviousAssignments() {
        var initial = Map.of(1L, 5, 2L, 0, 3L, 2);
        var plan = BalancedAssignmentPlanner.plan(LongStream.rangeClosed(1, 8).boxed().toList(), initial, new Random(2));
        assertEquals(Map.of(1L, 5, 2L, 5, 3L, 5), totals(initial, plan));
        assertEquals(0, initial.get(2L));
    }

    @Test void insufficientNewApplicationsGoToLeastLoadedReviewer() {
        var initial = Map.of(1L, 20, 2L, 0, 3L, 7);
        var plan = BalancedAssignmentPlanner.plan(List.of(10L, 11L), initial, new Random(2));
        assertTrue(plan.stream().allMatch(allocation -> allocation.reviewerId() == 2));
    }

    @Test void tiesCanSelectEveryReviewer() {
        var selected = new HashSet<Long>();
        var initial = Map.of(1L, 0, 2L, 0, 3L, 0);
        Random random = new Random(42);
        for (int i = 0; i < 100; i++) {
            selected.add(BalancedAssignmentPlanner.plan(List.of(1L), initial, random).getFirst().reviewerId());
        }
        assertEquals(initial.keySet(), selected);
    }

    @Test void handlesEmptyAndSingleReviewer() {
        assertTrue(BalancedAssignmentPlanner.plan(List.of(), Map.of(), new Random(1)).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> BalancedAssignmentPlanner.plan(List.of(1L), Map.of(), new Random(1)));
        assertTrue(BalancedAssignmentPlanner.plan(List.of(1L, 2L), Map.of(9L, 14), new Random(1))
                .stream().allMatch(allocation -> allocation.reviewerId() == 9));
    }

    private static Map<Long, Integer> totals(Map<Long, Integer> initial,
                                            List<BalancedAssignmentPlanner.Allocation> plan) {
        var totals = new HashMap<>(initial);
        plan.forEach(allocation -> totals.merge(allocation.reviewerId(), 1, Integer::sum));
        return totals;
    }

    private static int gap(Map<Long, Integer> totals) {
        return totals.values().stream().mapToInt(Integer::intValue).max().orElseThrow()
                - totals.values().stream().mapToInt(Integer::intValue).min().orElseThrow();
    }
}
