package dev.bapp;

/** Never send viewport-relative indices to the server. */
final class SewingGrid {
    static final int COLUMNS=9, ROWS=4, PAGE=COLUMNS*ROWS;
    static int maxRow(int size) { return Math.max(0,(size+COLUMNS-1)/COLUMNS-ROWS); }
    static int cell(int dx,int dy,int row,int size) {
        if(dx<0 || dx>=18*COLUMNS || dy<0 || dy>=18*ROWS || row<0 || row>maxRow(size)) return -1;
        int index=dx/18+COLUMNS*(row+dy/18);
        return index<size?index:-1;
    }
}
