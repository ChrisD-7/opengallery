(() => {
  const grid = document.getElementById("gallery-grid");
  const statusEl = document.getElementById("curator-status");
  const searchInput = document.getElementById("curator-search");
  const chips = Array.from(document.querySelectorAll(".chip[data-source]"));

  const heroImg = document.getElementById("hero-img");
  const heroTitle = document.getElementById("hero-title");
  const heroMeta = document.getElementById("hero-meta");

  let catalog = [];
  let activeSource = "all";
  let query = "";

  function setHero(item) {
    if (!item || !heroImg) return;
    heroImg.src = item.imageUrl;
    heroImg.alt = `${item.title} by ${item.artist}`;
    heroTitle.textContent = item.title;
    heroMeta.textContent = `${item.artist || "Unknown"} · ${item.sourceLabel}`;
  }

  function render() {
    if (!grid) return;
    const q = query.trim().toLowerCase();
    const filtered = catalog.filter((item) => {
      if (activeSource !== "all" && item.source !== activeSource) return false;
      if (!q) return true;
      return (
        (item.title || "").toLowerCase().includes(q) ||
        (item.artist || "").toLowerCase().includes(q) ||
        (item.sourceLabel || "").toLowerCase().includes(q)
      );
    });

    grid.innerHTML = "";
    const shown = filtered.slice(0, 12);
    shown.forEach((item) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "art-card";
      btn.addEventListener("click", () => {
        setHero(item);
        window.scrollTo({ top: 0, behavior: "smooth" });
      });

      const img = document.createElement("img");
      img.src = item.imageUrl;
      img.alt = item.title;
      img.loading = "lazy";
      img.addEventListener("error", () => {
        btn.remove();
      });

      const meta = document.createElement("div");
      meta.className = "art-card-meta";

      const title = document.createElement("span");
      title.className = "art-card-title";
      title.textContent = item.title;

      const sub = document.createElement("span");
      sub.className = "art-card-sub";
      sub.textContent = `${item.artist || "Unknown"} · ${item.sourceLabel}`;

      meta.append(title, sub);
      btn.append(img, meta);
      grid.appendChild(btn);
    });

    if (statusEl) {
      statusEl.textContent = `Showing ${shown.length} of ${filtered.length} matching works (${catalog.length} total in starter catalog). Click any painting to preview it in the hero frame.`;
    }
  }

  chips.forEach((chip) => {
    chip.addEventListener("click", () => {
      activeSource = chip.dataset.source || "all";
      chips.forEach((c) => c.classList.toggle("active", c === chip));
      render();
    });
  });

  if (searchInput) {
    searchInput.addEventListener("input", (e) => {
      query = e.target.value || "";
      render();
    });
  }

  fetch("catalog.json")
    .then((r) => r.json())
    .then((data) => {
      if (Array.isArray(data)) {
        catalog = data;
        if (catalog.length > 0) setHero(catalog[0]);
        render();
      }
    })
    .catch(() => {
      if (statusEl) statusEl.textContent = "Catalog preview unavailable offline.";
    });
})();
