/*
 * Copyright 2013 Hannes Janetzek
 * Copyright 2016-2019 devemux86
 * Copyright 2018 Gustl22
 * Copyright 2021 blakfast
 *
 * This file is part of the OpenScienceMap project (http://www.opensciencemap.org).
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Lesser General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.oscim.layers.tile.vector.labeling;

import org.oscim.core.MapPosition;
import org.oscim.core.Tile;
import org.oscim.layers.tile.MapTile;
import org.oscim.layers.tile.TileRenderer;
import org.oscim.layers.tile.TileSet;
import org.oscim.layers.tile.ZoomLimiter;
import org.oscim.map.Map;
import org.oscim.map.Viewport;
import org.oscim.renderer.bucket.SymbolBucket;
import org.oscim.renderer.bucket.SymbolItem;
import org.oscim.renderer.bucket.TextItem;
import org.oscim.theme.styles.TextStyle;
import org.oscim.utils.FastMath;
import org.oscim.utils.Parameters;
import org.oscim.utils.geom.OBB2D;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import static org.oscim.layers.tile.MapTile.State.NEW_DATA;
import static org.oscim.layers.tile.MapTile.State.READY;

/**
 * LabelPlacement of VTM 0.25.0 (LGPL 3.0), changed for BD Map. The original places the names of places anew each time,
 * in the order in which the tiles come, so names blink while the map moves. Here:
 * - the order is always the same: first the more important name, then the one already on the screen, then a fixed order;
 * - names from tiles of another zoom level are put at their right place;
 * - a name stays while its tile is still being read.
 */
public class SteadyPlacement {
    static final boolean dbg = false;

    public static final LabelTileData getLabels(MapTile tile) {
        return (LabelTileData) tile.getData(LabelLayer.LABEL_DATA);
    }

    private static final float DISTANCE_COEFFICIENT = 3;
    private static final float MIN_CAPTION_DIST = 5;
    private static final float MIN_WAY_DIST = 3;

    /**
     * thread local pool of for unused label items
     */
    private final LabelPool mPool = new LabelPool();

    private final TileSet mTileSet = new TileSet();
    private final TileRenderer mTileRenderer;
    private final Map mMap;
    private final ZoomLimiter mZoomLimiter;

    /**
     * list of current labels
     */
    private Label mLabels;

    private float mSquareRadius;

    /**
     * incremented each update, to prioritize labels
     * that became visible ealier.
     */
    private int mRelabelCnt;

    /* Zoom level of current tiles (initial value doesn't matter) */
    private Integer mZoom = Viewport.MIN_ZOOM_LEVEL;

    public SteadyPlacement(Map map, TileRenderer tileRenderer, ZoomLimiter zoomLimiter) {
        mMap = map;
        mTileRenderer = tileRenderer;
        mZoomLimiter = zoomLimiter;
    }

    /**
     * remove Label l from mLabels and return l.next
     */
    private Label removeLabel(Label l) {
        Label ret = (Label) l.next;
        mLabels = (Label) mPool.release(mLabels, l);
        return ret;
    }

    public void addLabel(Label l) {
        l.next = mLabels;
        mLabels = l;
    }

    private byte checkOverlap(Label l) {

        for (Label o = mLabels; o != null; ) {
            //check bounding box
            if (!Label.bboxOverlaps(l, o, 100)) {
                o = (Label) o.next;
                continue;
            }

            if (Label.shareText(l, o)) {
                // keep the label that was active earlier
                if (o.active <= l.active)
                    return 1;

                // keep the label with longer segment
                if (o.length < l.length) {
                    o = removeLabel(o);
                    continue;
                }
                // keep other
                return 2;
            }
            if (l.bbox.overlaps(o.bbox)) {
                if (o.active <= l.active)
                    return 1;

                if (!o.text.caption
                        && (o.text.priority > l.text.priority
                        || o.length < l.length)) {

                    o = removeLabel(o);
                    continue;
                }
                // keep other
                return 1;
            }
            o = (Label) o.next;
        }
        return 0;
    }

    private boolean isVisible(float x, float y) {
        // rough filter
        float dist = x * x + y * y;
        if (dist > mSquareRadius)
            return false;

        return true;
    }

    private boolean wayIsVisible(Label ti) {
        // rough filter
        float dist = ti.x * ti.x + ti.y * ti.y;
        if (dist < mSquareRadius)
            return true;

        dist = ti.x1 * ti.x1 + ti.y1 * ti.y1;
        if (dist < mSquareRadius)
            return true;

        dist = ti.x2 * ti.x2 + ti.y2 * ti.y2;
        if (dist < mSquareRadius)
            return true;

        return false;
    }

    private Label getLabel() {
        Label l = (Label) mPool.get();
        l.active = Integer.MAX_VALUE;

        return l;
    }

    private static float flipLongitude(float dx, int max) {
        // flip around date-line
        if (dx > max)
            dx = dx - max * 2;
        else if (dx < -max)
            dx = dx + max * 2;

        return dx;
    }

    private void placeLabelFrom(Label l, TextItem ti) {
        // set line endpoints relative to view to be able to
        // check intersections with label from other tiles
        float w = (ti.x2 - ti.x1) / 2f;
        float h = (ti.y2 - ti.y1) / 2f;

        l.x1 = l.x - w;
        l.y1 = l.y - h;
        l.x2 = l.x + w;
        l.y2 = l.y + h;
    }

    private Label addWayLabels(MapTile t, Label l, float dx, float dy,
                               double scale) {

        LabelTileData ld = getLabels(t);
        if (ld == null)
            return l;

        for (TextItem ti : ld.labels) {
            if (ti.text.caption)
                continue;

            /* acquire a TextItem to add to TextLayer */
            if (l == null)
                l = getLabel();

            /* check if path at current scale is long enough */
            if (!dbg && ti.width > ti.length * scale)
                continue;

            l.clone(ti);
            l.x = (float) ((dx + ti.x) * scale);
            l.y = (float) ((dy + ti.y) * scale);
            placeLabelFrom(l, ti);

            if (!wayIsVisible(l))
                continue;

            byte overlaps = -1;

            if (l.bbox == null)
                l.bbox = new OBB2D(l.x, l.y, l.x1, l.y1,
                        l.width + MIN_WAY_DIST,
                        l.text.fontHeight + MIN_WAY_DIST);
            else
                l.bbox.set(l.x, l.y, l.x1, l.y1,
                        l.width + MIN_WAY_DIST,
                        l.text.fontHeight + MIN_WAY_DIST);

            if (dbg || ti.width < ti.length * scale)
                overlaps = checkOverlap(l);

            if (dbg)
                Debug.addDebugBox(l, ti, overlaps, false, (float) scale);

            if (overlaps == 0) {
                addLabel(l);
                l.item = TextItem.copy(ti);
                l.tileX = t.tileX;
                l.tileY = t.tileY;
                l.tileZ = t.zoomLevel;
                l.active = mRelabelCnt;
                l = null;
            }
        }
        return l;
    }

    /** A name of a place that could be shown. */
    private static final class Caption {
        TextItem item;
        int tileX, tileY, tileZ;
        /* where it is in the world, 0 to 1 */
        double wx, wy;
        float x, y;
        boolean shown;
        int order;
    }

    /** The names shown after the last pass, by their text. */
    private HashMap<String, ArrayList<Caption>> mShown = new HashMap<>();

    private static final Comparator<Caption> ORDER = new Comparator<Caption>() {
        @Override
        public int compare(Caption a, Caption b) {
            int d = Integer.compare(a.item.text.priority, b.item.text.priority);
            if (d == 0 && a.shown != b.shown)
                d = a.shown ? -1 : 1;
            if (d == 0)
                d = Integer.compare(a.order, b.order);
            if (d == 0)
                d = Double.compare(a.wx, b.wx);
            return d;
        }
    };

    private static Caption find(ArrayList<Caption> list, double wx, double wy, double near) {
        if (list == null)
            return null;
        for (Caption c : list)
            if (Math.abs(c.wx - wx) < near && Math.abs(c.wy - wy) < near)
                return c;
        return null;
    }

    private void addCaptions(MapTile[] tiles, int cnt, MapPosition pos, float cos, float sin) {
        double world = Tile.SIZE * pos.scale;
        /* the same place in two tiles is never further apart than this */
        double near = 6 / world;
        ArrayList<Caption> all = new ArrayList<>();
        HashMap<String, ArrayList<Caption>> seen = new HashMap<>();

        for (int i = 0; i < cnt; i++) {
            MapTile t = tiles[i];
            if (!t.state(READY | NEW_DATA))
                continue;
            LabelTileData ld = getLabels(t);
            if (ld == null)
                continue;
            double size = (double) Tile.SIZE * (1 << t.zoomLevel);
            for (TextItem ti : ld.labels) {
                if (!ti.text.caption)
                    continue;
                double wx = ((double) t.tileX * Tile.SIZE + ti.x) / size;
                double wy = ((double) t.tileY * Tile.SIZE + ti.y) / size;
                float x = (float) ((wx - pos.x) * world);
                float y = (float) ((wy - pos.y) * world);
                if (!isVisible(x, y))
                    continue;
                ArrayList<Caption> same = seen.get(ti.label);
                if (find(same, wx, wy, near) != null)
                    continue;
                Caption c = new Caption();
                c.item = ti;
                c.tileX = t.tileX;
                c.tileY = t.tileY;
                c.tileZ = t.zoomLevel;
                c.wx = wx;
                c.wy = wy;
                c.x = x;
                c.y = y;
                c.order = ti.label.hashCode();
                c.shown = find(mShown.get(ti.label), wx, wy, near) != null;
                if (same == null)
                    seen.put(ti.label, same = new ArrayList<>(2));
                same.add(c);
                all.add(c);
            }
        }

        /* names whose tile isn't read yet stay */
        for (ArrayList<Caption> list : mShown.values())
            for (Caption o : list) {
                if (covered(tiles, cnt, o.wx, o.wy))
                    continue;
                float x = (float) ((o.wx - pos.x) * world);
                float y = (float) ((o.wy - pos.y) * world);
                if (!isVisible(x, y))
                    continue;
                o.x = x;
                o.y = y;
                o.shown = true;
                all.add(o);
            }

        Collections.sort(all, ORDER);
        HashMap<String, ArrayList<Caption>> shown = new HashMap<>();
        Label l = null;

        O:
        for (Caption c : all) {
            if (l == null)
                l = getLabel();
            l.clone(c.item);
            l.x = c.x;
            l.y = c.y;
            if (l.bbox == null)
                l.bbox = new OBB2D();
            /* a new name needs a little more room than one that is there, so none comes and goes at the limit */
            float room = c.shown ? 0 : 4 * MIN_CAPTION_DIST;
            l.bbox.setNormalized(l.x, l.y, cos, -sin,
                    l.width + room,
                    l.text.fontHeight + room / 2,
                    l.text.dy);

            for (Label o = mLabels; o != null; o = (Label) o.next)
                if ((o.text.caption || o.text.priority <= l.text.priority) && l.bbox.overlaps(o.bbox))
                    continue O;
            /* it has room: names of roads under it go */
            for (Label o = mLabels; o != null; ) {
                if (!o.text.caption && l.bbox.overlaps(o.bbox)) {
                    o = removeLabel(o);
                    continue;
                }
                o = (Label) o.next;
            }

            addLabel(l);
            l.item = TextItem.copy(c.item);
            l.tileX = c.tileX;
            l.tileY = c.tileY;
            l.tileZ = c.tileZ;
            l.active = mRelabelCnt;
            l = null;

            /* keep it apart from the tile, that may be thrown away */
            TextItem own = new TextItem();
            own.label = c.item.label;
            own.text = c.item.text;
            own.width = c.item.width;
            own.length = c.item.length;
            own.x = c.item.x;
            own.y = c.item.y;
            c.item = own;
            ArrayList<Caption> list = shown.get(own.label);
            if (list == null)
                shown.put(own.label, list = new ArrayList<>(2));
            list.add(c);
        }
        mShown = shown;
        mPool.release(l);
    }

    private static boolean covered(MapTile[] tiles, int cnt, double wx, double wy) {
        for (int i = 0; i < cnt; i++) {
            MapTile t = tiles[i];
            if (!t.state(READY | NEW_DATA))
                continue;
            int n = 1 << t.zoomLevel;
            if ((int) (wx * n) == t.tileX && (int) (wy * n) == t.tileY)
                return true;
        }
        return false;
    }

    /** For tests: the names on the screen now. */
    public synchronized Set<String> shownNames() {
        Set<String> r = new HashSet<>();
        HashMap<String, ArrayList<Caption>> m = mShown;
        for (String k : m.keySet())
            for (Caption c : m.get(k))
                r.add(k + "|" + c.x + "|" + c.y);
        return r;
    }

    boolean updateLabels(LabelTask work) {

        /* get current tiles */
        int lastZoom = mZoom;
        mZoom = mTileRenderer.getVisibleTiles(mTileSet, true);
        boolean changedTiles = mZoom != null;

        // set to last zoom in case of tiles didn't change
        if (!changedTiles)
            mZoom = lastZoom;

        if (mTileSet.cnt == 0) {
            return false;
        }

        MapPosition pos = work.pos;
        boolean changedPos = mMap.viewport().getMapPosition(pos);

        /* do not loop! */
        if (!changedTiles && !changedPos)
            return false;

        if (mZoom < mZoomLimiter.getMinZoom() || mZoom > mZoomLimiter.getMaxZoom())
            return false;

        mRelabelCnt++;

        int cnt = mTileSet.cnt;
        MapTile[] tiles;
        int zoom;
        if (mZoom > mZoomLimiter.getZoomLimit()) {
            // render from zoom limit tiles (avoid duplicates and null)
            Set<MapTile> hashTiles = new HashSet<>();
            for (int i = 0; i < cnt; i++) {
                MapTile t = mZoomLimiter.getTile(mTileSet.tiles[i]);
                if (t == null)
                    continue;
                hashTiles.add(t);
            }

            cnt = hashTiles.size();
            tiles = hashTiles.toArray(new MapTile[cnt]);
            zoom = mZoomLimiter.getZoomLimit();
        } else {
            tiles = mTileSet.tiles;
            zoom = mZoom;
        }

        /* estimation for visible area to be labeled */
        if (Parameters.DISTANT_LABELS) {
            int mw = mMap.getWidth();
            int mh = mMap.getHeight();
            float k = pos.tilt / mMap.viewport().getMaxTilt() * DISTANCE_COEFFICIENT;
            if (k < 0.5)
                k = 0.5f;
            mSquareRadius = (mw * mw + mh * mh) * k;
        } else {
            int mw = (mMap.getWidth() + Tile.SIZE) / 2;
            int mh = (mMap.getHeight() + Tile.SIZE) / 2;
            mSquareRadius = mw * mw + mh * mh;
        }

        /* scale of tiles zoom-level relative to current position */
        double scale = pos.scale / (1 << zoom);

        double angle = Math.toRadians(pos.bearing);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);

        int maxx = Tile.SIZE << (zoom - 1);

        // FIXME ???
        SymbolBucket sl = work.symbolLayer;
        sl.clearItems();

        double tileX = (pos.x * (Tile.SIZE << zoom));
        double tileY = (pos.y * (Tile.SIZE << zoom));

        /* put current label to previous label */
        Label prevLabels = mLabels;

        /* new labels */
        mLabels = null;
        Label l = null;

        /* add currently active labels first */
        for (l = prevLabels; l != null; ) {

            if (l.text.caption) {
                // TODO!!!
                l = mPool.releaseAndGetNext(l);
                continue;
            }

            int diff = l.tileZ - zoom;
            if (diff > 1 || diff < -1) {
                l = mPool.releaseAndGetNext(l);
                continue;
            }

            float div = FastMath.pow(diff);
            float sscale = (float) (pos.scale / (1 << l.tileZ));

            // plus 10 to rather keep label and avoid flickering
            if (l.width > (l.length + 10) * sscale) {
                l = mPool.releaseAndGetNext(l);
                continue;
            }

            float dx = (float) (l.tileX * Tile.SIZE - tileX * div);
            float dy = (float) (l.tileY * Tile.SIZE - tileY * div);

            dx = flipLongitude(dx, maxx);
            l.x = (float) ((dx + l.item.x) * sscale);
            l.y = (float) ((dy + l.item.y) * sscale);
            placeLabelFrom(l, l.item);

            if (!wayIsVisible(l)) {
                l = mPool.releaseAndGetNext(l);
                continue;
            }

            l.bbox.set(l.x, l.y, l.x1, l.y1,
                    l.width + MIN_WAY_DIST,
                    l.text.fontHeight + MIN_WAY_DIST);

            byte overlaps = checkOverlap(l);

            if (dbg)
                Debug.addDebugBox(l, l.item, overlaps, true, sscale);

            if (overlaps == 0) {
                Label ll = l;
                l = (Label) l.next;

                ll.next = null;
                addLabel(ll);
                continue;
            }
            l = mPool.releaseAndGetNext(l);
        }

        /* add way labels */
        for (int i = 0; i < cnt; i++) {
            MapTile t = tiles[i];
            if (!t.state(READY | NEW_DATA))
                continue;

            /* a tile of another zoom level can stand in for one that isn't read yet */
            double own = pos.scale / (1 << t.zoomLevel);
            float dx = (float) (t.tileX * (double) Tile.SIZE - pos.x * Tile.SIZE * (1 << t.zoomLevel));
            float dy = (float) (t.tileY * (double) Tile.SIZE - pos.y * Tile.SIZE * (1 << t.zoomLevel));

            l = addWayLabels(t, l, dx, dy, own);
        }

        l = (Label) mPool.release(l);

        /* add caption */
        addCaptions(tiles, cnt, pos, cos, sin);

        for (Label ti = mLabels; ti != null; ti = (Label) ti.next) {
            /* add caption symbols */
            if (ti.text.caption) {
                if (ti.text.bitmap != null || ti.text.texture != null) {
                    SymbolItem s = SymbolItem.pool.get();
                    if (ti.text.bitmap != null)
                        s.bitmap = ti.text.bitmap;
                    else
                        s.texRegion = ti.text.texture;
                    s.x = ti.x;
                    s.y = ti.y;
                    s.billboard = true;
                    sl.addSymbol(s);
                }
                continue;
            }

            /* flip way label orientation */
            if (cos * (ti.x2 - ti.x1) - sin * (ti.y2 - ti.y1) < 0) {
                float tmp = ti.x1;
                ti.x1 = ti.x2;
                ti.x2 = tmp;

                tmp = ti.y1;
                ti.y1 = ti.y2;
                ti.y2 = tmp;
            }
        }

        /* add symbol items */
        for (int i = 0; i < cnt; i++) {
            MapTile t = tiles[i];
            if (!t.state(READY | NEW_DATA))
                continue;

            /* a tile of another zoom level can stand in for one that isn't read yet */
            double own = pos.scale / (1 << t.zoomLevel);
            float dx = (float) (t.tileX * (double) Tile.SIZE - pos.x * Tile.SIZE * (1 << t.zoomLevel));
            float dy = (float) (t.tileY * (double) Tile.SIZE - pos.y * Tile.SIZE * (1 << t.zoomLevel));

            LabelTileData ld = getLabels(t);
            if (ld == null)
                continue;

            for (SymbolItem ti : ld.symbols) {
                if (ti.bitmap == null && ti.texRegion == null)
                    continue;

                float x = (float) ((dx + ti.x) * own);
                float y = (float) ((dy + ti.y) * own);

                if (!isVisible(x, y))
                    continue;

                SymbolItem s = SymbolItem.pool.get();
                if (ti.bitmap != null)
                    s.bitmap = ti.bitmap;
                else
                    s.texRegion = ti.texRegion;
                s.x = x;
                s.y = y;
                s.billboard = ti.billboard;
                s.rotation = ti.rotation;
                sl.addSymbol(s);
            }
        }


        /* draw text to bitmaps and create vertices */
        work.textLayer.labels = groupLabels(mLabels);
        work.textLayer.prepare();
        work.textLayer.labels = null;

        /* remove tile locks */
        mTileRenderer.releaseTiles(mTileSet);

        return true;
    }

    public void cleanup() {
        mLabels = (Label) mPool.releaseAll(mLabels);
        mTileSet.releaseTiles();
        mShown = new HashMap<>();
    }

    /**
     * group labels by string and type
     */
    protected Label groupLabels(Label labels) {
        for (Label cur = labels; cur != null; cur = (Label) cur.next) {
            /* keep pointer to previous for removal */
            Label p = cur;
            TextStyle t = cur.text;
            float w = cur.width;

            /* iterate through following */
            for (Label l = (Label) cur.next; l != null; l = (Label) l.next) {

                if (w != l.width || t != l.text || !cur.label.equals(l.label)) {
                    p = l;
                    continue;
                } else if (cur.next == l) {
                    l.label = cur.label;
                    p = l;
                    continue;
                }
                l.label = cur.label;

                /* insert l after cur */
                Label tmp = (Label) cur.next;
                cur.next = l;

                /* continue outer loop at l */
                cur = l;

                /* remove l from previous place */
                p.next = l.next;
                l.next = tmp;

                /* continue from previous */
                l = p;
            }
        }
        return labels;
    }
}
