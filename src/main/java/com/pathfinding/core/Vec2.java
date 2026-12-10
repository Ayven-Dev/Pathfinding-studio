package com.pathfinding.core;

/**
 * Point 2D en coordonnées réelles. Une case vaut une unité : la case (cx, cy) a pour centre
 * (cx + 0.5, cy + 0.5).
 */
public record Vec2(double x, double y) {

    public static Vec2 ofCellCenter(int cx, int cy) {
        return new Vec2(cx + 0.5, cy + 0.5);
    }

    public Vec2 sub(Vec2 o)        { return new Vec2(x - o.x, y - o.y); }
    public double lengthSq()       { return x * x + y * y; }
    public double distance(Vec2 o) { return Math.sqrt(sub(o).lengthSq()); }

    /** Heading en radians : 0 vers les x croissants, pi/2 vers les y croissants. */
    public double heading()        { return Math.atan2(y, x); }

    @Override
    public String toString() {
        return String.format("(%.2f, %.2f)", x, y);
    }
}
