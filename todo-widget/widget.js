const M = Modifier;
const K = { ground: ColorProvider("#2046B4", "#132D77"), ink: ColorProvider("#FFFFFF", "#FFFFFF"), soft: ColorProvider("#CED6EF", "#BDC5D9"), line: ColorProvider("#758CD0", "#6D7DAB"), box: ColorProvider("#173796", "#0B1F5B"), accent: ColorProvider("#F6DA6F", "#F6DA6F"), onAccent: ColorProvider("#132D77", "#132D77"), track: ColorProvider("#4665C1", "#495D96") };
const say = (text, size, weight, color, m = M, more) => Text(String(text), m, { fontSize: size, fontWeight: weight, color, letterSpacing: 0, maxLines: 1, overflow: TextOverflow.Ellipsis, ...(more?.maxLines > 1 && size < 20 ? { lineHeight: size * 1.3 } : {}), ...more });
const heroSize = (value, room, most = 34) => [48, 34, 28].find(s => s <= most && [...String(value)].reduce((w, c) => w + (/[a-z .,:]/.test(c) ? 0.52 : 0.6), 0) * s <= room * 0.92) ?? 20;
const tick = (done, says) => Box((done ? M.size(22).background(K.accent, CircleShape) : M.size(22).border(2, K.soft, CircleShape)).semantics({ contentDescription: says }), { contentAlignment: Alignment.Center }, done ? Icon("check", M.size(14), { tint: K.onAccent, bold: true }) : null);
const isFull = s => s.tasks.length >= 40 || unescape(encodeURIComponent(JSON.stringify(s))).length > 12000;

const keyOf = (ms, zone) => new Intl.DateTimeFormat("en-CA", { timeZone: zone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(ms));
const history = (ctx, high) => {
  const days = [6, 5, 4, 3, 2, 1, 0].map(i => ctx.now - i * 86400000), counts = days.map(d => ctx.state.log[keyOf(d, ctx.timeZone)] ?? 0), top = Math.max(1, ...counts);
  const total = counts.reduce((a, b) => a + b, 0);
  return Column(M.fillMaxWidth().semantics({ contentDescription: total + " tasks done in 7 days" }), { verticalArrangement: Arrangement.spacedBy(6) },
    say((ctx.width < 200 ? "This week: " : "Done this week: ") + total, 13, FontWeight.Normal, K.soft),
    Row(M.fillMaxWidth().height(high), { verticalAlignment: Alignment.Bottom, horizontalArrangement: Arrangement.spacedBy(ctx.width < 200 ? 3 : 6) },
      counts.map((n, i) => Box(M.weight(1).height(n ? Math.max(10, Math.round(high * n / top)) : 8).background(n || i === 6 ? K.accent : K.track, RoundedCornerShape(4))))),
    Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.spacedBy(ctx.width < 200 ? 3 : 6) },
      days.map(d => say(new Intl.DateTimeFormat(ctx.locale, { weekday: "narrow", timeZone: ctx.timeZone }).format(new Date(d)), 13, FontWeight.Normal, K.soft, M.weight(1), { textAlign: TextAlign.Center }))));
};

widget = {
  initialState: { tasks: [], next: 1, log: {} },
  refreshMinutes: 720,
  timeline(ctx) {
    return Array.from({ length: 2 }, (_, i) => { const d = new Date(ctx.now); return { at: new Date(d.getFullYear(), d.getMonth(), d.getDate() + i + 1).getTime() + 1000, state: {} }; });
  },
  actions: {
    add(ctx, a) {
      const words = String(a?.text ?? "").trim();
      if (!words) throw new Error("empty");
      if (isFull(ctx.state)) throw new Error("full");
      ctx.state.tasks = [...ctx.state.tasks, { id: ctx.state.next++, words, done: false }];
    },
    toggle(ctx, a) {
      const log = { ...ctx.state.log }, today = keyOf(ctx.now, ctx.timeZone);
      ctx.state.tasks = ctx.state.tasks.map(t => {
        if (t.id !== a.id || t.done === !!a.value) return t;
        const day = a.value ? today : t.day;
        log[day] = Math.max(0, (log[day] ?? 0) + (a.value ? 1 : -1));
        return { ...t, done: !!a.value, day };
      });
      ctx.state.log = Object.fromEntries(Object.entries(log).sort().slice(-14));
    },
    clear(ctx) { ctx.state.tasks = ctx.state.tasks.filter(t => !t.done); },
  },
  render(ctx) {
    const W = ctx.width, H = ctx.height, E = W < 150 || H < 130 ? 16 : 20, wide = ctx.size === "wide";
    const side = wide && (W >= 300 || H < 130), compact = !side && H < 220, high = H >= 360, V = H < 130 ? 8 : 16;
    const tasks = ctx.state.tasks, done = tasks.filter(t => t.done).length, left = tasks.length - done, full = isFull(ctx.state);
    const value = !tasks.length ? "No tasks" : left ? left + " left" : "All done";
    const headW = side ? W >= 300 ? Math.max(172, Math.round(W * 0.46)) : 136 : W;
    const middle = { verticalAlignment: Alignment.CenterVertically };
    const add = FilledIconButton(M.size(40), { onClick: action("add"), enabled: !full, colors: IconButtonDefaults.filledIconButtonColors({ containerColor: K.accent, contentColor: K.onAccent }) }, Icon("add", M.size(20), { bold: true, contentDescription: full ? "List full" : "Add a task" }));
    const title = Row(M.fillMaxWidth(), { ...middle, horizontalArrangement: Arrangement.spacedBy(8) }, say("To-do", 17, FontWeight.SemiBold, K.ink, M.weight(1)), add);
    const hero = say(value, heroSize(value, headW - 2 * E), FontWeight.Bold, K.ink, M.fillMaxWidth());
    const share = tasks.length ? done / tasks.length : 0, barW = headW - 2 * E;
    const bar = Box(M.width(barW).height(12).clip(CircleShape).background(K.track), { contentAlignment: Alignment.CenterStart },
      Box(M.width(Math.max(12, Math.round(barW * share))).height(12).background(K.accent, CircleShape)));
    const sub = say(done ? done + " of " + tasks.length + " done" : tasks.length ? "Tick them off" : "Type or share one", 13, FontWeight.Normal, K.soft, M.fillMaxWidth(), { maxLines: 2 });
    const listW = side ? W - headW - 16 : W - 2 * E, rs = listW < 200 ? 13 : 15;
    const list = (m, room) => {
      if (!tasks.length) {
        return Column(m.background(K.box, RoundedCornerShape(16)).padding(room < 60 ? 4 : 12), { verticalArrangement: Arrangement.Center, horizontalAlignment: Alignment.CenterHorizontally },
          room >= 90 ? Icon("checklist", M.size(room >= 150 ? 64 : 32), { tint: K.accent }) : null, room >= 90 ? Spacer(M.height(8)) : null, say("Add a task", rs, FontWeight.Medium, K.soft, M, { maxLines: 2, textAlign: TextAlign.Center }));
      }
      const k = Math.max(1, Math.floor(room / (44 * Math.min(ctx.fontScale, 1.2))));
      return LazyColumn(m,
        itemsIndexed(tasks, { key: (i, t) => t.id }, (i, t) => Row(M.fillMaxWidth().fillParentMaxHeight(1 / k).toggleable(t.done, action("toggle", { id: t.id })).padding({ vertical: H >= 480 ? 2 : 0 }).background(H >= 480 ? K.box : Color.Transparent, RoundedCornerShape(12)).padding({ horizontal: H >= 480 ? 12 : 0 }), { ...middle, horizontalArrangement: Arrangement.spacedBy(listW < 200 ? 8 : 12) },
          tick(t.done, listW >= 260 ? "Task " + (i + 1) : (t.done ? "Done, task " : "To do, task ") + (i + 1)), say(t.words, rs, FontWeight.Medium, t.done ? K.soft : K.ink, M.weight(1), { maxLines: 2, ...(t.done ? { textDecoration: TextDecoration.LineThrough } : {}) }),
          listW >= 260 ? say(t.done ? "Done" : "To do", 13, FontWeight.Normal, K.soft) : null)),
        done ? item({ key: "clear" }, Box(M.fillMaxWidth().fillParentMaxHeight(1 / k), { contentAlignment: Alignment.CenterStart },
          OutlinedButton(M.height(32), { onClick: action("clear"), shape: CircleShape, border: BorderStroke(1, K.line), colors: ButtonDefaults.outlinedButtonColors({ contentColor: K.ink }), contentPadding: PaddingValues({ horizontal: 12 }) }, say("Clear", 13, FontWeight.Medium)))) : null);
    };
    const paint = child => Surface({ color: K.ground, contentColor: K.ink }, child);
    if (side) {
      return paint(Row(M.fillMaxSize(),
        Column(M.width(headW).fillMaxHeight().padding({ horizontal: E, vertical: V }), title, Spacer(M.weight(1)), hero, H < 160 ? null : [sub, Spacer(M.height(8)), bar]),
        list(M.weight(1).fillMaxHeight().padding({ end: 16, top: V, bottom: V }), H - 2 * V)));
    }
    if (compact) {
      const short = H < 130, narrow = W < 200;
      const head = narrow && !short && tasks.length && left
        ? Column(M.weight(1), say(left, 28, FontWeight.Bold, K.ink), say("left", 13, FontWeight.Normal, K.soft))
        : say(value, 20, FontWeight.Bold, K.ink, M.weight(1), { maxLines: 2 });
      return paint(Column(M.fillMaxSize().padding({ start: E, end: E, top: V, bottom: E }),
        Row(M.fillMaxWidth().height(short ? 40 : 52), { ...middle, horizontalArrangement: Arrangement.spacedBy(8) }, head, add),
        Spacer(M.height(4)),
        list(M.weight(1).fillMaxWidth(), H - V - E - (short ? 40 : 52) - 4)));
    }
    const small = ctx.size === "small", barsH = H >= 480 ? 96 : 44;
    const room = H - 16 - E - 40 - 4 - 40 - (small ? 0 : 17) - 28 - (high ? barsH + 52 : 0);
    return paint(Column(M.fillMaxSize().padding({ start: E, end: E, top: 16, bottom: E }),
      title, Spacer(M.height(4)), hero, small ? null : sub, Spacer(M.height(8)), bar, Spacer(M.height(8)),
      list(M.weight(1).fillMaxWidth(), Math.max(32, room)),
      high ? [Spacer(M.height(12)), history(ctx, barsH)] : null));
  },
};
