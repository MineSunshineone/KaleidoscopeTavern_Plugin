package ict.minesunshineone.tavern.block.entity;

/** Source text limits and top anchoring, without guessing the viewer's font glyph widths. */
public record BoardTextLayout(int width,int maximumLines,int lineHeight,float pixel,double baseline,String text,int lines) {
    public static BoardTextLayout of(String text,boolean sandwich,boolean large){
        int width=sandwich?55:large?232:63,maximum=sandwich?8:11,height=sandwich?10:12;float pixel=sandwich?.01f:.012f;
        String[] split=text.split("\n",-1);int lines=Math.min(maximum,split.length);
        String visible=String.join("\n",java.util.Arrays.copyOf(split,lines));
        return new BoardTextLayout(width,maximum,height,pixel,sandwich?1.06:1.535,visible,lines);
    }
    public double top(){return baseline+19*pixel;}
    // TextDisplay uses ten pixels per row; keep the top fixed while the source chalkboard's twelve-pixel spacing remains pending.
    public double bottom(){return top()-((lines-1)*10+9)*pixel;}
}
