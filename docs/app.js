(() => {
  const grid = document.getElementById("gallery-grid");
  const noteEl = document.getElementById("collection-note");
  const searchInput = document.getElementById("curator-search");
  const tabs = Array.from(document.querySelectorAll(".tab[data-source]"));

  const heroLink = document.getElementById("hero-link");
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
    if (heroLink) {
      heroLink.href = item.objectURL || item.fullImageUrl || item.imageUrl;
    }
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
      const link = document.createElement("a");
      link.className = "art-item";
      link.href = item.objectURL || item.fullImageUrl || item.imageUrl;
      link.target = "_blank";
      link.rel = "noopener";

      const img = document.createElement("img");
      img.src = item.imageUrl;
      img.alt = item.title;
      img.loading = "lazy";
      img.addEventListener("error", () => {
        link.remove();
      });

      const caption = document.createElement("div");
      caption.className = "art-caption";

      const title = document.createElement("span");
      title.className = "art-title";
      title.textContent = item.title;

      const sub = document.createElement("span");
      sub.className = "art-sub";
      sub.textContent = `${item.artist || "Unknown"} · ${item.sourceLabel}`;

      caption.append(title, sub);
      link.append(img, caption);
      grid.appendChild(link);
    });

    if (noteEl) {
      noteEl.textContent = filtered.length === 0
        ? "No matching works."
        : `${shown.length} of ${filtered.length} works shown. Each image links to its museum record.`;
    }
  }

  tabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      activeSource = tab.dataset.source || "all";
      tabs.forEach((t) => t.classList.toggle("active", t === tab));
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
      if (noteEl) noteEl.textContent = "";
    });
})();
