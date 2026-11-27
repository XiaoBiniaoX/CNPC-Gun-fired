package bincnpc.gun;

import bincnpc.gun.client.gui.editor.*;
import bincnpc.gun.client.gui.editor.EditorLayout.*;
import bincnpc.gun.api.client.DrawerApi;
import bincnpc.gun.api.client.LeaveHandler;
import bincnpc.gun.common.config.ConfigSchema;
import bincnpc.gun.common.config.Parameter;
import bincnpc.gun.slashblade.action.ActionConfig;
import com.google.gson.*;
import java.util.*;

/** Viewport and draft regression checks without starting Minecraft or an OpenGL context. */
public final class EditorChecks {
    private static int checks;
    public static void main(String[] args) { run(); }
    public static void run() {
        checks = 0; scaling(); viewports(); menu(); drawers(); leaving(); languages(); drafts(); graphs();
        System.out.println("CNPCGUN_EDITOR_CHECKS=" + checks + " PASSED");
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejected(Runnable operation, String message) {
        checks++; try { operation.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError(message);
    }
    private static boolean inside(Box outer, Box inner) {
        return inner.width() > 0 && inner.height() > 0 && inner.x() >= outer.x() && inner.y() >= outer.y()
            && inner.right() <= outer.right() && inner.bottom() <= outer.bottom();
    }
    private static boolean separate(List<Box> boxes) {
        for (int i = 0; i < boxes.size(); i++) for (int j = i + 1; j < boxes.size(); j++) if (boxes.get(i).intersects(boxes.get(j))) return false;
        return true;
    }
    private static void scaling() {
        // Framebuffer sizes, not preselected logical viewports: auto scale caused the reported regressions.
        for (int[] pixels : new int[][]{{854,480},{1280,720},{1366,768},{1600,900},{1920,1080},{2560,1440},{3840,2160}}) {
            int vanilla = Math.min(pixels[0] / 320, pixels[1] / 240);
            for (int preferred = 1; preferred <= vanilla; preferred++) {
                int scale = EditorLayout.guiScale(pixels[0], pixels[1], preferred);
                int w = (pixels[0] + scale - 1) / scale, h = (pixels[1] + scale - 1) / scale;
                check(scale <= preferred && scale >= 1 && w >= 640 && h >= 360, "editor scale preserves usable space and smaller user scales");
                Box view = new EditorLayout(w, h).body;
                FormGrid grid = EditorLayout.formGrid(view, List.of(new FormField(1,false),new FormField(1,false)), false, 0);
                check(grid.cells().get(0).row().y() == grid.cells().get(1).row().y(), "physical window reaches the two-column form breakpoint");
            }
        }
        check(EditorLayout.guiScale(320, 240, 1) == 1, "small physical windows retain native scale");
    }
    private static void viewports() {
        for (int[] size : new int[][]{{320,240},{427,240},{640,360},{854,480},{960,540},{1280,720}}) {
            int w = size[0], h = size[1]; EditorLayout layout = new EditorLayout(w, h); Box screen = new Box(0,0,w,h);
            check(inside(screen, layout.header) && inside(screen, layout.footer) && inside(screen, layout.workspace) && inside(screen, layout.sidebar), "fullscreen panels within viewport");
            check(separate(List.of(layout.header, layout.sidebar, layout.workspace, layout.footer)), "panel regions do not overlap");
            check(inside(layout.header, new Box(8,7,84,20)) && inside(layout.footer, layout.saveButton()) && inside(layout.footer, layout.discardButton())
                && !layout.saveButton().intersects(layout.discardButton()), "return and save remain reachable");
            List<Box> navigation = new ArrayList<>(), slots = new ArrayList<>();
            for (int i = 0; i < 7; i++) navigation.add(layout.navigation(i));
            for (int i = 0; i < 6; i++) slots.add(layout.weaponSlot(i));
            check(navigation.stream().allMatch(box -> inside(layout.sidebar, box)) && separate(navigation), "three drawers and their expanded items fit");
            check(slots.stream().allMatch(box -> inside(layout.body, box) && box.width() >= 26) && separate(slots), "six labelled weapon slots fit");
            check(slots.stream().noneMatch(box -> box.intersects(layout.weaponForm())), "slot cards are separate from switch rules");
            check(inside(layout.body, layout.weaponForm()) && layout.weaponForm().height() >= 58, "switch rules have a scrollable viewport");
            check(inside(layout.body, layout.listPane()) && inside(layout.body, layout.detailPane()) && !layout.listPane().intersects(layout.detailPane()), "master and detail geometry");
            Box dialog = EditorLayout.dialog(w,h), content = EditorLayout.dialogContent(dialog);
            check(inside(screen, dialog) && inside(dialog, content), "dialog stays on screen");
            List<InventorySlot> inventory = EditorLayout.inventorySlots(content);
            Set<Integer> indexes = new HashSet<>(); inventory.forEach(slot -> indexes.add(slot.index()));
            check(inventory.size() == 37 && indexes.size() == 37 && indexes.contains(40) && indexes.containsAll(java.util.stream.IntStream.range(0,36).boxed().toList()), "inventory maps all main and offhand slots once");
            check(inventory.stream().allMatch(slot -> inside(content, slot.box()) && slot.box().width() >= 22), "inventory icons and offhand stay within content");
            check(separate(inventory.stream().map(InventorySlot::box).toList()), "inventory source slots do not overlap");
            check(inventory.stream().noneMatch(slot -> slot.box().intersects(new Box(dialog.x()+10,dialog.bottom()-28,dialog.width()-20,20))), "inventory cannot cover dialog buttons");
            form(layout.weaponForm(), true);
            form(layout.body, false);
            form(content, false);
            form(new Box(content.x()+104,content.y(),content.width()-104,content.height()-24), false);
        }
        check(EditorLayout.clampScroll(-100,300,60) == 0 && EditorLayout.clampScroll(999,300,60) == 240 && EditorLayout.clampScroll(999,10,60) == 0, "scroll bounds include short forms");
        EditorLayout layout = new EditorLayout(320, 240);
        int drawerHeight = 3 * 24 + 30 * 20;
        int lastPageY = layout.sidebar.y() + 24 + 29 * 20 - EditorLayout.clampScroll(9999, drawerHeight, layout.sidebar.height());
        check(inside(layout.sidebar, new Box(layout.sidebar.x() + 6, lastPageY, layout.sidebar.width() - 6, 18)), "expanded addon drawers remain reachable by sidebar scrolling");
    }
    private static void form(Box view, boolean compact) {
        List<FormField> fields = List.of(new FormField(1,true), new FormField(1,false), new FormField(1,true),
            new FormField(0,false), new FormField(2,true), new FormField(3,true), new FormField(1,true), new FormField(1,false));
        FormGrid grid = EditorLayout.formGrid(view, fields, compact, 0);
        check(grid.cells().size() == fields.size() && separate(grid.cells().stream().map(FormCell::row).toList()), "headings and component rows do not collide");
        boolean valid = true;
        for (int i = 0; i < grid.cells().size(); i++) {
            FormCell cell = grid.cells().get(i);
            for (Box input : cell.controls()) {
                Box rendered = fields.get(i).text() ? new Box(input.x()-4,input.y()-4,input.width()+8,input.height()+8) : input;
                valid &= inside(cell.row(), rendered) && input.width() >= 28;
            }
            valid &= separate(cell.controls());
        }
        check(valid, "form controls and their borders fit their rows");
        check(grid.cells().get(4).row().width() == view.width()-12 && grid.cells().get(5).row().width() == view.width()-12, "ranges and vectors use the full form width");
        int offset = EditorLayout.clampScroll(9999,grid.totalHeight(),view.height()-8);
        FormGrid scrolled = EditorLayout.formGrid(view,fields,compact,offset);
        check(scrolled.cells().get(scrolled.cells().size()-1).row().bottom() <= view.bottom()-4, "last form row is fully reachable");
    }
    private static Map<Integer, MenuTabLayout.Position> positions(List<MenuTabLayout.Tab> input, int top, int width) {
        Map<Integer,MenuTabLayout.Position> result = new HashMap<>();
        for (MenuTabLayout.Position p : MenuTabLayout.arrange(input,87,4,top,width)) result.put(p.id(),p);
        return result;
    }
    private static void menu() {
        for (int[] widths : new int[][]{{48,48,22,39,48,48,48,48,18,30},{46,38,24,62,60,40,38,36,18,42}}) {
            int[] ids = {1,2,3,4,5,6,7,87,0,66}; List<MenuTabLayout.Tab> first = new ArrayList<>();
            for (int i=0;i<ids.length;i++) first.add(new MenuTabLayout.Tab(ids[i],widths[i]));
            List<MenuTabLayout.Tab> second = new ArrayList<>(first); Collections.swap(second,6,7);
            Map<Integer,MenuTabLayout.Position> a = positions(first,20,420), b = positions(second,20,420);
            check(a.equals(b) && a.size() == 10, "magic and gun injection order gives the same header");
            check(a.get(87).x() >= a.get(7).x()+widths[6] && a.get(87).y() == a.get(7).y(), "weapons follows magic without overlap");
            List<Box> boxes = new ArrayList<>();
            for (int i=0;i<ids.length;i++) { MenuTabLayout.Position p=a.get(ids[i]); boxes.add(new Box(p.x(),p.y(),widths[i],25)); }
            check(separate(boxes) && boxes.stream().allMatch(box -> inside(new Box(4,0,420,48),box)), "Chinese and English header fits above the original panel");
            check(a.get(0).y() == 3 && a.get(66).y() == 3, "close and delete remain at the top");
        }
        List<MenuTabLayout.Tab> overflow = List.of(new MenuTabLayout.Tab(1,120),new MenuTabLayout.Tab(2,120),new MenuTabLayout.Tab(7,120),new MenuTabLayout.Tab(87,48),new MenuTabLayout.Tab(0,18));
        Map<Integer,MenuTabLayout.Position> rows = positions(overflow,64,420);
        check(rows.get(1).y() >= 0 && rows.get(87).y()-rows.get(1).y() >= 26, "wrapped rows leave room for the selected native tab");
    }
    private static void drafts() {
        EditorDraft draft = new EditorDraft(); JsonObject base = new JsonObject();
        for (int i=0;i<70;i++) base.addProperty("setting."+i,0);
        for (String id : List.of("gun.minRange","gun.range","gun.minInterval","gun.maxInterval","gun.reloadMinTicks","gun.reloadMaxTicks","ammo.minimumReserve","ammo.reserveLimit")) base.addProperty(id,0);
        for (int slot=0;slot<3;slot++) { base.addProperty("throw.slot"+slot+".minRange",0); base.addProperty("throw.slot"+slot+".maxRange",0); }
        List<String> slotFields = List.of("priority","minRangeEnabled","minRange","maxRangeEnabled","maxRange","maxHealthEnabled","maxHealth");
        for (int slot=0;slot<6;slot++) for (String key : slotFields) {
            if (key.endsWith("Enabled")) base.addProperty("weapon.slot"+slot+"."+key,false);
            else base.addProperty("weapon.slot"+slot+"."+key,0);
        }
        for (int i=0;i<31;i++) draft.set(base,"setting."+i,new JsonPrimitive(1));
        draft.set(base,"gun.minRange",new JsonPrimitive(1));
        for (int i=31;i<70;i++) draft.set(base,"setting."+i,new JsonPrimitive(1));
        for (String id : base.keySet()) if (!id.startsWith("setting.")) draft.set(base,id,
            base.get(id).getAsJsonPrimitive().isBoolean() ? new JsonPrimitive(true) : new JsonPrimitive(1));
        List<JsonObject> batches = draft.batches(32); Set<String> submittedKeys = new HashSet<>(); Map<String,Integer> batchFor = new HashMap<>();
        for (int i=0;i<batches.size();i++) {
            JsonObject batch = batches.get(i); check(batch.size() > 0 && batch.size() <= 32, "save batch respects the server limit");
            for (String key : batch.keySet()) { check(submittedKeys.add(key), "each changed field is submitted once"); batchFor.put(key,i); }
        }
        check(submittedKeys.equals(base.keySet()), "batching retains every edited field");
        check(batchFor.get("gun.minRange").equals(batchFor.get("gun.range")) && batchFor.get("gun.minInterval").equals(batchFor.get("gun.maxInterval"))
            && batchFor.get("ammo.minimumReserve").equals(batchFor.get("ammo.reserveLimit")), "dependent ranges stay in one transaction");
        for (int slot=0;slot<3;slot++) check(batchFor.get("throw.slot"+slot+".minRange").equals(batchFor.get("throw.slot"+slot+".maxRange")), "throwing distance bounds are saved atomically");
        check(batchFor.get("gun.reloadMinTicks").equals(batchFor.get("gun.reloadMaxTicks")), "reload duration bounds are saved atomically");
        for (int slot=0;slot<6;slot++) {
            String prefix="weapon.slot"+slot+".";
            check(slotFields.stream().map(key -> batchFor.get(prefix+key)).allMatch(batchFor.get(prefix+"priority")::equals), "all settings and switches for a weapon slot stay together");
        }
        JsonObject first=batches.get(0); String editedAgain=first.keySet().iterator().next();
        draft.set(base,editedAgain,new JsonPrimitive(2)); draft.acknowledge(first);
        check(draft.value(base,editedAgain).getAsInt() == 2 && draft.size() == base.size()-first.size()+1, "acknowledgement retains edits made after submission");
        JsonObject snapshot=draft.snapshot(); snapshot.addProperty(editedAgain,99);
        check(draft.value(base,editedAgain).getAsInt() == 2 && base.get(editedAgain).getAsInt() == 0, "draft snapshots cannot mutate draft or server data");
        draft.set(base,editedAgain,new JsonPrimitive(0)); check(!draft.snapshot().has(editedAgain), "restoring the server value clears the change");
        draft.clear(); check(!draft.dirty() && draft.batches(32).isEmpty(), "discard leaves no save work");
        check(!draft.value(null,"gun.reloadSpeedEnabled").getAsBoolean() && draft.value(new JsonObject(),"gun.reloadMinTicks").getAsInt() == 30,
            "old editor snapshots recover missing reload controls from schema defaults");
        JsonObject missing = new JsonObject(); missing.add("gun.reloadMaxTicks",JsonNull.INSTANCE);
        check(draft.value(missing,"gun.reloadMaxTicks").getAsInt() == 60 && draft.value(null,"unknown.option").isJsonNull(), "null values use known defaults without inventing unknown fields");
    }
    private static void drawers() {
        var drawer = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("editorchecks", "tools");
        var embedded = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("editorchecks", "embedded");
        var dialog = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("editorchecks", "dialog");
        var title = net.minecraft.network.chat.Component.literal("Extension");
        DrawerApi.registerDrawer(drawer, title);
        DrawerApi.registerPage(embedded, drawer, title, context -> null);
        DrawerApi.registerDialogPage(dialog, drawer, title, context -> null);
        var pages = DrawerApi.pages(drawer);
        check(pages.size() == 2 && pages.get(0).id().equals(embedded) && !pages.get(0).dialog()
            && pages.get(1).dialog(), "work area is the default; dialogs have a distinct entry point");
        rejected(() -> DrawerApi.registerPage(embedded, drawer, title, context -> null), "duplicate extension page rejected");
        rejected(() -> DrawerApi.registerDrawer(DrawerApi.GUN, title), "built-in drawers cannot be replaced");
        rejected(() -> DrawerApi.registerPage(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("editorchecks", "missing"),
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("editorchecks", "unknown"), title, context -> null), "unknown drawer rejected");
        JsonObject summary = new JsonObject(); summary.addProperty("value", 1);
        int[] closed = new int[2];
        var context = new DrawerApi.Context(new UUID(0, 1), summary, screen -> {}, () -> closed[0]++, () -> closed[1]++);
        summary.addProperty("value", 2); context.snapshot().addProperty("value", 3);
        check(context.snapshot().get("value").getAsInt() == 1, "embedded page receives only detached summary copies");
        context.closeDialog().run(); context.closePage().run();
        check(closed[0] == 1 && closed[1] == 1, "closing a nested dialog is distinct from leaving its work area page");
    }
    private static JsonObject sample() {
        return JsonParser.parseString("""
            {"id":"combo","entryNode":"start","future":{"value":3},"nodes":[
              {"id":"start","action":"slashblade:test/first","onSuccess":"target","onFailure":"fallback","onTimeout":"wait"},
              {"id":"target","action":"slashblade:test/last","parameters":{"count":2}},
              {"id":"fallback","action":"slashblade:test/fallback","onSuccess":"target","onTimeout":"target"},
              {"id":"wait","action":"slashblade:test/wait","onFailure":"target"}]}
            """).getAsJsonObject();
    }
    private static void leaving() {
        var methods = LeaveHandler.class.getDeclaredMethods();
        check(LeaveHandler.class.isInterface() && java.lang.reflect.Modifier.isPublic(LeaveHandler.class.getModifiers())
            && methods.length == 1 && methods[0].getName().equals("requestLeave") && methods[0].getReturnType() == void.class
            && Arrays.equals(methods[0].getParameterTypes(), new Class<?>[]{Runnable.class}), "optional public leave hook has the exact addon contract");
        int[] left = {0}; Runnable leave = () -> left[0]++;
        LeaveHandler clean = Runnable::run;
        clean.requestLeave(leave);
        check(left[0] == 1, "a clean addon page can continue immediately");
        LeaveHandler cancelled = continuation -> {};
        cancelled.requestLeave(leave);
        check(left[0] == 1, "cancelled addon departure does not run its continuation");
        Runnable[] pending = {null}; LeaveHandler saving = continuation -> pending[0] = continuation;
        saving.requestLeave(leave);
        check(left[0] == 1 && pending[0] != null, "addon save can retain the continuation without leaving");
        pending[0].run();
        check(left[0] == 2, "addon save acknowledgement can finish the deferred departure");
    }
    private static void languages() {
        List<Parameter> fields = new ArrayList<>(Arrays.asList(ConfigSchema.all()));
        fields.addAll(Arrays.asList(ActionConfig.SCHEMA));
        Set<String> keys = new HashSet<>(); fields.forEach(field -> keys.add(field.label));
        for (String setting : List.of("gun.prefire", "gun.lostSight", "ammo.reloadTiming", "ammo.source", "ammo.priority"))
            for (String option : ConfigSchema.get(setting).values) keys.add("cnpcgun.editor.option." + option.toLowerCase(Locale.ROOT));
        keys.add("cnpcgun.editor.option.reload_native"); keys.add("cnpcgun.editor.option.reload_custom");
        for (String hint : List.of("returnPrimaryHint", "playerAnimationHint", "predictiveAimHint")) keys.add("cnpcgun.editor." + hint);
        for (int slot = 0; slot < 3; slot++) for (String setting : List.of("timing", "trajectory", "area", "lostTarget"))
            for (String option : ConfigSchema.get("throw.slot" + slot + "." + setting).values) keys.add("cnpcgun.editor.throw.option." + option.toLowerCase(Locale.ROOT));
        Set<String> previous = null;
        Map<String, List<String>> placeholders = new HashMap<>();
        for (String locale : List.of("en_us", "zh_cn", "ru_ru")) {
            String path = "/assets/cnpcgun/lang/" + locale + ".json";
            try (var stream = EditorChecks.class.getResourceAsStream(path)) {
                check(stream != null, "bundled locale exists: " + locale);
                JsonObject entries = JsonParser.parseString(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                check(entries.entrySet().stream().allMatch(entry -> entry.getValue().isJsonPrimitive()
                    && entry.getValue().getAsJsonPrimitive().isString() && !entry.getValue().getAsString().isBlank()), "locale entries contain text: " + locale);
                for (String key : keys) check(entries.has(key), "schema labels and computed tooltips have language text: " + locale + " / " + key);
                if (previous != null) check(previous.equals(entries.keySet()), "Chinese, English and Russian locale keys match");
                for (var entry : entries.entrySet()) {
                    List<String> tokens = java.util.regex.Pattern.compile("%(?:\\d+\\$)?[sd]").matcher(entry.getValue().getAsString())
                        .results().map(java.util.regex.MatchResult::group).toList();
                    if (locale.equals("en_us")) placeholders.put(entry.getKey(), tokens);
                    else check(tokens.equals(placeholders.get(entry.getKey())), "translation placeholders match: " + locale + " / " + entry.getKey());
                }
                previous = new HashSet<>(entries.keySet());
            } catch (java.io.IOException failure) { throw new AssertionError("Could not read " + path, failure); }
        }
    }
    private static void graphs() {
        JsonObject source=sample(); GraphDraft draft=new GraphDraft(source,"combo"); draft.validateEdges();
        source.getAsJsonObject("future").addProperty("value",9);
        check(draft.graph.getAsJsonObject("future").get("value").getAsInt()==3 && !draft.dirty(), "stored graph is copied and unknown data is retained");
        check(draft.node("wait").get("onTimeout").getAsString().equals("target"), "legacy timeout inherits the failure branch");
        draft.positions.put("target",new GraphDraft.Point(20,30));
        JsonObject target=draft.node("target").deepCopy(); target.addProperty("id","finish"); draft.update("target",target);
        check(draft.node("start").get("onSuccess").getAsString().equals("finish") && draft.node("wait").get("onFailure").getAsString().equals("finish")
            && draft.node("fallback").get("onTimeout").getAsString().equals("finish"), "renaming preserves success, failure and timeout references");
        check(draft.positions.containsKey("finish") && !draft.positions.containsKey("target") && !draft.graph.has("positions"), "canvas positions follow rename without entering NPC data");
        JsonObject entry=draft.node("start").deepCopy(); entry.addProperty("id","opening"); draft.update("start",entry);
        check(draft.graph.get("entryNode").getAsString().equals("opening"), "entry node follows rename");
        JsonObject before=draft.graph.deepCopy(), bad=draft.node("finish").deepCopy(); bad.addProperty("onSuccess","opening");
        rejected(() -> draft.update("finish",bad), "cyclic edit rejected"); check(draft.graph.equals(before), "failed cyclic edit rolls back the whole graph");
        bad.addProperty("onSuccess","absent"); rejected(() -> draft.update("finish",bad), "dangling edit rejected"); check(draft.graph.equals(before), "failed dangling edit rolls back");
        JsonObject duplicate=draft.node("finish").deepCopy(); duplicate.addProperty("id","opening"); rejected(() -> draft.update("finish",duplicate), "duplicate node names rejected");
        String copy=draft.copy("finish"); draft.node(copy).getAsJsonObject("parameters").addProperty("count",4);
        check(draft.node("finish").getAsJsonObject("parameters").get("count").getAsInt()==2, "copying a node isolates parameter edits");
        Map<String,JsonObject> unchanged=new HashMap<>(); for(String id:draft.ids()) unchanged.put(id,draft.node(id).deepCopy());
        List<String> order=draft.ids(); draft.reorder(copy,-1);
        check(!draft.ids().equals(order) && draft.ids().stream().allMatch(id -> draft.node(id).equals(unchanged.get(id))), "display order changes do not rewrite connections");
        draft.graph.addProperty("entryNode","finish"); draft.remove("finish");
        check(draft.graph.get("entryNode").getAsString().equals(draft.ids().get(0)), "deleting the entry chooses an existing node");
        check(draft.node("opening").get("onSuccess").getAsString().equals("end") && draft.node("wait").get("onFailure").getAsString().equals("end")
            && draft.node("fallback").get("onTimeout").getAsString().equals("end"), "deleting a target clears all branch types");
        draft.validateEdges(); JsonObject saved=draft.graph.deepCopy(); draft.graph.addProperty("note","later edit"); draft.acknowledge(saved);
        check(draft.dirty(), "save acknowledgement does not discard a newer graph edit"); draft.acknowledge(draft.graph); check(!draft.dirty(), "current graph acknowledgement clears dirty state");
        GraphDraft invalid=new GraphDraft(sample(),"combo"); invalid.graph.addProperty("entryNode","absent"); rejected(invalid::validateEdges,"entry target must exist");
        GraphDraft fresh=new GraphDraft(null,"new_combo"); String a=fresh.add("slashblade:test/first"), b=fresh.add("slashblade:test/second");
        check(fresh.dirty() && fresh.graph.get("entryNode").getAsString().equals(a) && fresh.node(a).get("onSuccess").getAsString().equals(b), "new nodes create a usable sequential combo");
        fresh.remove(a); fresh.remove(b); check(fresh.nodes().isEmpty() && fresh.graph.get("entryNode").getAsString().isEmpty(), "removing the last node leaves no dangling entry");
        JsonObject broken=sample(); broken.add("nodes",JsonNull.INSTANCE); JsonObject retained=broken.deepCopy();
        rejected(() -> new GraphDraft(broken,"combo"), "null node collections are reported instead of silently erasing a combo");
        check(broken.equals(retained), "rejected graph data remains available for recovery");
        JsonObject optional=sample(); optional.getAsJsonArray("nodes").get(0).getAsJsonObject().add("conditions",JsonNull.INSTANCE);
        GraphDraft recovered=new GraphDraft(optional,"combo");
        check(recovered.node("start").getAsJsonArray("conditions").isEmpty() && optional.getAsJsonArray("nodes").get(0).getAsJsonObject().get("conditions").isJsonNull(),
            "null optional conditions are normalized only in the copied editor draft");
        JsonObject missingAction=sample(); missingAction.getAsJsonArray("nodes").get(0).getAsJsonObject().remove("action");
        rejected(() -> new GraphDraft(missingAction,"combo"), "missing node action is reported without a null dereference");
    }
}
