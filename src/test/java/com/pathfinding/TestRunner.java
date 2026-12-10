package com.pathfinding;

import com.pathfinding.algorithms.GridAlgorithmsTest;
import com.pathfinding.algorithms.HybridAStarTest;
import com.pathfinding.algorithms.StructuresTest;
import com.pathfinding.core.ContractTest;
import com.pathfinding.core.GridWorldTest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lanceur de tests sans dépendance : appelle les méthodes publiques {@code testXxx()} de chaque classe listée.
 * Un test échoue s'il lève une exception ; le code de sortie est alors non nul.
 */
public final class TestRunner {

    private static final List<Class<?>> TEST_CLASSES = List.of(
            GridWorldTest.class, ContractTest.class, StructuresTest.class,
            GridAlgorithmsTest.class, HybridAStarTest.class);

    private TestRunner() {}

    public static void main(String[] args) throws Exception {
        int run = 0;
        List<String> failures = new ArrayList<>();
        for (Class<?> testClass : TEST_CLASSES) {
            Object instance = testClass.getDeclaredConstructor().newInstance();
            List<Method> tests = new ArrayList<>();
            for (Method m : testClass.getMethods()) {
                if (m.getName().startsWith("test") && m.getParameterCount() == 0) tests.add(m);
            }
            tests.sort(Comparator.comparing(Method::getName));
            for (Method test : tests) {
                run++;
                String label = testClass.getSimpleName() + "." + test.getName();
                try {
                    test.invoke(instance);
                    System.out.println("  ok   " + label);
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    failures.add(label + " : " + cause);
                    System.out.println("  FAIL " + label + " : " + cause);
                    if (!(cause instanceof AssertionError)) cause.printStackTrace(System.out);
                }
            }
        }
        System.out.println();
        System.out.println(run + " tests, " + failures.size() + " échec(s)");
        failures.forEach(f -> System.out.println("  - " + f));
        if (!failures.isEmpty()) System.exit(1);
    }
}
