package com.shad.photosearch;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.signature.ObjectKey;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Square thumbnails with optional section titles. Items are Media, Db.Doc (documents) or String titles. */
public class GridAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void click(Object item);

        void hold(Object item);
    }

    private final Listener listener;
    public final List<Object> items = new ArrayList<>();
    public final Set<Media> selected = new HashSet<>();
    public boolean selecting;

    public GridAdapter(Listener l) { listener = l; }

    public void set(List<?> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    public GridLayoutManager.SpanSizeLookup spans(int columns) {
        return new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int i) { return items.get(i) instanceof String ? columns : 1; }
        };
    }

    @Override public int getItemCount() { return items.size(); }

    @Override public int getItemViewType(int i) { return items.get(i) instanceof String ? 1 : 0; }

    private static class Square extends FrameLayout {
        Square(Context c) { super(c); }

        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }
    }

    private static class Cell extends RecyclerView.ViewHolder {
        ImageView image, heart, check;
        TextView label;

        Cell(Square v) { super(v); }
    }

    @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
        Context c = parent.getContext();
        if (type == 1) {
            TextView t = Ui.text(c, "", 20, Ui.fg(c), true);
            t.setPadding(Ui.dp(c, 14), Ui.dp(c, 22), Ui.dp(c, 12), Ui.dp(c, 10));
            t.setLetterSpacing(-0.01f);
            t.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerView.ViewHolder(t) { };
        }
        Square box = new Square(c);
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
        int gap = Ui.dp(c, 1.5f);
        lp.setMargins(gap, gap, gap, gap);
        box.setLayoutParams(lp);
        Cell h = new Cell(box);
        h.image = new ImageView(c);
        h.image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        h.image.setBackground(Ui.round(Ui.card(c), Ui.dp(c, 5)));
        h.image.setClipToOutline(true);
        box.addView(h.image, new FrameLayout.LayoutParams(-1, -1));
        h.label = Ui.text(c, "", 12, Color.WHITE, true);
        h.label.setShadowLayer(6, 0, 1, Color.BLACK);
        h.label.setPadding(Ui.dp(c, 5), 0, Ui.dp(c, 5), Ui.dp(c, 3));
        h.label.setMaxLines(3);
        box.addView(h.label, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END));
        h.heart = new ImageView(c);
        h.heart.setImageDrawable(new Icon(Icon.HEART_FILLED, Color.WHITE));
        box.addView(h.heart, new FrameLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16), Gravity.BOTTOM | Gravity.START));
        h.check = new ImageView(c);
        h.check.setImageDrawable(new Icon(Icon.CHECK, Ui.BLUE));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24), Gravity.BOTTOM | Gravity.END);
        cp.setMargins(0, 0, Ui.dp(c, 5), Ui.dp(c, 5));
        box.addView(h.check, cp);
        return h;
    }

    @Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int i) {
        Object item = items.get(i);
        if (item instanceof String) {
            ((TextView) holder.itemView).setText((String) item);
            return;
        }
        Cell h = (Cell) holder;
        h.itemView.setOnClickListener(v -> listener.click(item));
        h.itemView.setOnLongClickListener(v -> {
            listener.hold(item);
            return true;
        });
        if (item instanceof Media) {
            Media m = (Media) item;
            Glide.with(h.image).load(m.uri).signature(new ObjectKey(m.modified)).centerCrop().into(h.image);
            h.label.setText(m.video ? Media.clock(m.duration) : "");
            h.heart.setVisibility(m.favorite ? View.VISIBLE : View.GONE);
            boolean on = selected.contains(m);
            h.check.setVisibility(on ? View.VISIBLE : View.GONE);
            h.image.setAlpha(on ? 0.6f : 1f);
            h.itemView.setContentDescription(m.name);
        } else {
            Db.Doc d = (Db.Doc) item;
            Glide.with(h.image).clear(h.image);
            h.image.setImageDrawable(null);
            h.image.setAlpha(1f);
            h.label.setText(d.name);
            h.heart.setVisibility(View.GONE);
            h.check.setVisibility(View.GONE);
            h.itemView.setContentDescription(d.name);
        }
    }
}
