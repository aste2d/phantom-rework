package uk.aste.phantom;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Bounded, loaded-chunk-only three-dimensional routing for carrying a passenger. */
public final class FlightRoute {
    private record Node(BlockPos pos, double cost, double priority) {}
    private final ArrayDeque<Vec3> points = new ArrayDeque<>();
    private long nextSearch;
    private Vec3 destination;
    private boolean direct;

    public Vec3 waypoint(Phantom phantom, Vec3 goal) {
        long now = phantom.level().getGameTime();
        if (now >= nextSearch || destination == null || destination.distanceToSqr(goal) > 4) {
            destination = goal;
            nextSearch = now + 20;
            direct = clearSegment(phantom, goal);
            if (direct) points.clear();
            else {
                search(phantom, goal);
                // Native phantom steering cannot reliably turn around one-block grid corners.
                // Use the furthest visible point, retaining the collision-checked route around walls.
                Vec3 visible = null;
                for (Vec3 point : points) {
                    if (!clearSegment(phantom, point)) break;
                    visible = point;
                }
                if (visible != null) while (!points.isEmpty() && !points.peek().equals(visible)) points.remove();
            }
        }
        if (direct) return goal;
        while (!points.isEmpty() && points.peek().distanceToSqr(phantom.position()) < 1) points.remove();
        return points.isEmpty() ? phantom.position() : points.peek();
    }

    private void search(Phantom phantom, Vec3 goal) {
        points.clear();
        BlockPos start = phantom.blockPosition();
        BlockPos end = BlockPos.containing(goal);
        var open = new PriorityQueue<Node>(Comparator.comparingDouble(Node::priority));
        var costs = new HashMap<BlockPos, Double>();
        var parents = new HashMap<BlockPos, BlockPos>();
        open.add(new Node(start, 0, start.distSqr(end)));
        costs.put(start, 0d);
        BlockPos best = start;
        double bestDistance = start.distSqr(end);
        int visited = 0;
        while (!open.isEmpty() && visited++ < 512) {
            Node node = open.remove();
            if (node.cost > costs.getOrDefault(node.pos, Double.MAX_VALUE)) continue;
            double distance = node.pos.distSqr(end);
            if (distance < bestDistance) { best = node.pos; bestDistance = distance; }
            if (distance <= 1) break;
            for (Direction direction : Direction.values()) {
                BlockPos next = node.pos.relative(direction);
                if (next.distSqr(start) > 24 * 24 || !clear(phantom, next)) continue;
                double cost = node.cost + 1;
                if (cost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                costs.put(next, cost);
                parents.put(next, node.pos);
                open.add(new Node(next, cost, cost + Math.sqrt(next.distSqr(end))));
            }
        }
        while (!best.equals(start)) {
            points.addFirst(Vec3.atBottomCenterOf(best));
            best = parents.get(best);
            if (best == null) { points.clear(); break; }
        }
    }

    private boolean clear(Phantom phantom, BlockPos pos) {
        return clear(phantom, Vec3.atBottomCenterOf(pos));
    }

    private boolean clearSegment(Phantom phantom, Vec3 end) {
        Vec3 delta = end.subtract(phantom.position());
        int steps = Math.max(1, (int)Math.ceil(delta.length() * 2));
        if (steps > 192) return false;
        for (int i = 1; i <= steps; i++)
            if (!clear(phantom, phantom.position().add(delta.scale((double)i / steps)))) return false;
        return true;
    }

    private boolean clear(Phantom phantom, Vec3 point) {
        var level = phantom.level();
        BlockPos pos = BlockPos.containing(point);
        if (!level.hasChunkAt(pos) || pos.getY() < level.getMinY()) return false;
        AABB box = phantom.getBoundingBox().move(point.subtract(phantom.position())).deflate(.05);
        if (!phantom.getPassengers().isEmpty()) {
            var passenger = phantom.getPassengers().getFirst();
            box = box.expandTowards(0, passenger.getBbHeight() + .5, 0);
        }
        return level.noCollision(phantom, box) && level.getFluidState(pos).isEmpty();
    }
}
