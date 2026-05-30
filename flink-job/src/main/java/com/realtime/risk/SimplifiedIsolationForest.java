package com.realtime.risk;

import java.io.Serializable;
import java.util.*;

public class SimplifiedIsolationForest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int numTrees;
    private final int maxDepth;
    private final int sampleSize;
    private final List<IsolationTree> trees;
    private final Random random;

    private static final double EPSILON = 1e-8;

    public SimplifiedIsolationForest(int numTrees, int maxDepth, int sampleSize) {
        this.numTrees = numTrees;
        this.maxDepth = maxDepth;
        this.sampleSize = sampleSize;
        this.trees = new ArrayList<>();
        this.random = new Random(42);
    }

    public void train(List<double[]> samples) {
        trees.clear();
        for (int i = 0; i < numTrees; i++) {
            List<double[]> subsample = subsample(samples, sampleSize);
            trees.add(buildTree(subsample, 0));
        }
    }

    private List<double[]> subsample(List<double[]> samples, int size) {
        List<double[]> result = new ArrayList<>(samples);
        Collections.shuffle(result, random);
        return result.subList(0, Math.min(size, result.size()));
    }

    private IsolationTree buildTree(List<double[]> samples, int depth) {
        if (depth >= maxDepth || samples.size() <= 1) {
            return new IsolationTree(null, null, -1, -1, samples.size());
        }

        int numFeatures = samples.get(0).length;
        int splitFeature = random.nextInt(numFeatures);

        double min = Double.MAX_VALUE;
        double max = Double.MIN_VALUE;
        for (double[] sample : samples) {
            min = Math.min(min, sample[splitFeature]);
            max = Math.max(max, sample[splitFeature]);
        }

        if (Math.abs(max - min) < EPSILON) {
            return new IsolationTree(null, null, -1, -1, samples.size());
        }

        double splitValue = min + random.nextDouble() * (max - min);

        List<double[]> left = new ArrayList<>();
        List<double[]> right = new ArrayList<>();

        for (double[] sample : samples) {
            if (sample[splitFeature] < splitValue) {
                left.add(sample);
            } else {
                right.add(sample);
            }
        }

        return new IsolationTree(
            buildTree(left, depth + 1),
            buildTree(right, depth + 1),
            splitFeature,
            splitValue,
            samples.size()
        );
    }

    public double anomalyScore(double[] sample) {
        if (trees.isEmpty()) {
            return 0.5;
        }

        double totalPathLength = 0;
        for (IsolationTree tree : trees) {
            totalPathLength += pathLength(sample, tree, 0);
        }

        double avgPathLength = totalPathLength / numTrees;
        double expectedPathLength = expectedPathLength(sampleSize);

        double score = Math.pow(2, -avgPathLength / expectedPathLength);
        return Math.min(Math.max(score, 0.0), 1.0);
    }

    private double pathLength(double[] sample, IsolationTree node, int currentDepth) {
        if (node.left == null && node.right == null) {
            return currentDepth + adjustmentFunction(node.size);
        }

        if (sample[node.splitFeature] < node.splitValue) {
            return pathLength(sample, node.left, currentDepth + 1);
        } else {
            return pathLength(sample, node.right, currentDepth + 1);
        }
    }

    private double expectedPathLength(int n) {
        if (n <= 1) {
            return 0;
        }
        return 2 * (Math.log(n - 1) + 0.5772156649) - 2 * (n - 1) / n;
    }

    private double adjustmentFunction(int n) {
        if (n <= 1) {
            return 0;
        }
        return 2 * (Math.log(n - 1) + 0.5772156649) - 2 * (n - 1) / n;
    }

    private static class IsolationTree implements Serializable {
        private static final long serialVersionUID = 1L;

        final IsolationTree left;
        final IsolationTree right;
        final int splitFeature;
        final double splitValue;
        final int size;

        IsolationTree(IsolationTree left, IsolationTree right, int splitFeature, double splitValue, int size) {
            this.left = left;
            this.right = right;
            this.splitFeature = splitFeature;
            this.splitValue = splitValue;
            this.size = size;
        }
    }
}
