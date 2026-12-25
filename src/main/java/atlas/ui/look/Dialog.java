package atlas.ui.look;

import atlas.ui.look.data.Row;

import java.util.ArrayList;
import java.util.List;

public final class Dialog {
    public static final class Field {
        public final String label;
        public String value;
        public final boolean need, hide;

        Field(String label, String value, boolean need, boolean hide) {
            this.label = label;
            this.value = value;
            this.need = need;
            this.hide = hide;
        }
    }

    public final String title;
    public String text = "";
    public final List<Field> fields = new ArrayList<Field>();
    public final List<Row> rows = new ArrayList<Row>();
    public final String ok;
    public String no = "Cancel";
    public boolean danger;

    public boolean wrong;

    public int want;
    public final String key;
    final java.util.function.Consumer<Dialog> act;
    Runnable refuse;

    private static int count;

    Dialog(String title, String ok, java.util.function.Consumer<Dialog> act) {
        this.title = title;
        this.ok = ok;
        this.act = act;
        this.key = "dl" + count++;
    }

    public Dialog text(String t) {
        this.text = t;
        return this;
    }

    public Dialog field(String label, String value, boolean need) {
        this.fields.add(new Field(label, value, need, false));
        return this;
    }

    public Dialog secret(String label) {
        this.fields.add(new Field(label, "", true, true));
        return this;
    }

    public Dialog row(Row r) {
        this.rows.add(r);
        return this;
    }

    public Dialog danger() {
        this.danger = true;
        return this;
    }

    public Dialog no(String label, Runnable act) {
        this.no = label;
        this.refuse = act;
        return this;
    }

    public String value(int i) {
        return this.fields.get(i).value.trim();
    }
}
