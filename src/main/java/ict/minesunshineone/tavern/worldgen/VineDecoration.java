package ict.minesunshineone.tavern.worldgen;

public record VineDecoration(float probability, int maxVines, int maxLength) {
    public VineDecoration {
        if (!Float.isFinite(probability) || probability < 0 || probability > 1 || maxVines < 1 || maxVines > 16 || maxLength < 1 || maxLength > 16)
            throw new IllegalArgumentException("Invalid wild grape tree decoration profile");
    }
    public interface Space<P> {
        Iterable<P> leaves();
        P below(P pos, int count);
        boolean air(P pos);
        void set(P pos, boolean head);
        int nextInt(int bound);
        float nextFloat();
    }
    public <P> void place(Space<P> space) {
        int limit = space.nextInt(maxVines) + 1, placed = 0;
        for (P leaf : space.leaves()) {
            if (placed >= limit) break;
            if (space.nextFloat() >= probability) continue;
            P start = space.below(leaf, 1);
            boolean belowAir = space.air(start), belowTwoAir = space.air(space.below(leaf, 2));
            if (!belowAir || !belowTwoAir) continue;
            int length = space.nextInt(maxLength) + 1;
            P pos = start;
            for (int i = 0; i < length && space.air(pos); i++) {
                boolean head = i == length - 1 || !space.air(space.below(pos, 1));
                // Upstream's terminal branch omits its head write; keep one-block chains and growing tips functional.
                space.set(pos, head);
                if (head) break;
                pos = space.below(pos, 1);
            }
            placed++;
        }
    }
}
