(() => {
  const docList = document.getElementById("doc-list");
  const listEmpty = document.getElementById("list-empty");
  const uploadForm = document.getElementById("upload-form");
  const uploadStatus = document.getElementById("upload-status");
  const uploadBtn = document.getElementById("upload-btn");
  const fileInput = document.getElementById("file-input");
  const fileLabel = document.getElementById("file-label");
  const titleInput = document.getElementById("title-input");
  const refreshBtn = document.getElementById("refresh-btn");
  const askForm = document.getElementById("ask-form");
  const askBtn = document.getElementById("ask-btn");
  const askStatus = document.getElementById("ask-status");
  const questionInput = document.getElementById("question-input");
  const answerArea = document.getElementById("answer-area");
  const answerText = document.getElementById("answer-text");
  const citationList = document.getElementById("citation-list");
  const askHint = document.getElementById("ask-hint");

  function setStatus(el, message, kind) {
    el.textContent = message || "";
    el.classList.remove("is-error", "is-ok");
    if (kind) {
      el.classList.add(kind === "error" ? "is-error" : "is-ok");
    }
  }

  async function readError(response) {
    try {
      const payload = await response.json();
      if (payload && payload.error) {
        return payload.error;
      }
    } catch (_) {
      // fall through
    }
    return "请求失败（HTTP " + response.status + "）";
  }

  function renderDocs(docs) {
    docList.innerHTML = "";
    const empty = !docs || docs.length === 0;
    listEmpty.hidden = !empty;
    askHint.hidden = !empty;

    (docs || []).forEach((doc) => {
      const item = document.createElement("li");
      const title = document.createElement("div");
      title.className = "doc-title";
      title.textContent = doc.title || doc.filename;

      const del = document.createElement("button");
      del.type = "button";
      del.className = "danger";
      del.textContent = "删除";
      del.addEventListener("click", () => deleteDoc(doc.id, doc.filename));

      const meta = document.createElement("div");
      meta.className = "doc-meta";
      meta.textContent = doc.filename + " · " + doc.chunkCount + " 块 · id " + doc.id;

      item.append(title, del, meta);
      docList.appendChild(item);
    });
  }

  async function loadDocs() {
    const response = await fetch("/api/documents");
    if (!response.ok) {
      setStatus(uploadStatus, await readError(response), "error");
      return;
    }
    renderDocs(await response.json());
  }

  async function deleteDoc(id, filename) {
    if (!window.confirm("删除文档「" + filename + "」及其全部分块？")) {
      return;
    }
    const response = await fetch("/api/documents/" + encodeURIComponent(id), { method: "DELETE" });
    if (!response.ok && response.status !== 204) {
      setStatus(uploadStatus, await readError(response), "error");
      return;
    }
    setStatus(uploadStatus, "已删除 " + filename, "ok");
    await loadDocs();
  }

  fileInput.addEventListener("change", () => {
    const file = fileInput.files && fileInput.files[0];
    fileLabel.textContent = file ? file.name : "选择 .md / .txt 文件";
  });

  uploadForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    const file = fileInput.files && fileInput.files[0];
    if (!file) {
      setStatus(uploadStatus, "请先选择文件", "error");
      return;
    }
    const body = new FormData();
    body.append("file", file);
    if (titleInput.value.trim()) {
      body.append("title", titleInput.value.trim());
    }

    uploadBtn.disabled = true;
    setStatus(uploadStatus, "正在入库…");
    try {
      const response = await fetch("/api/documents", { method: "POST", body });
      if (!response.ok) {
        setStatus(uploadStatus, await readError(response), "error");
        return;
      }
      const doc = await response.json();
      setStatus(uploadStatus, "已入库「" + doc.title + "」· " + doc.chunkCount + " 块", "ok");
      uploadForm.reset();
      fileLabel.textContent = "选择 .md / .txt 文件";
      await loadDocs();
    } catch (error) {
      setStatus(uploadStatus, error.message || "上传失败", "error");
    } finally {
      uploadBtn.disabled = false;
    }
  });

  askForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    const question = questionInput.value.trim();
    if (!question) {
      setStatus(askStatus, "请输入问题", "error");
      return;
    }

    askBtn.disabled = true;
    setStatus(askStatus, "检索并生成中…");
    answerArea.hidden = true;
    try {
      const response = await fetch("/api/ask", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ question }),
      });
      if (!response.ok) {
        setStatus(askStatus, await readError(response), "error");
        return;
      }
      const result = await response.json();
      answerText.textContent = result.answer || "";
      citationList.innerHTML = "";
      (result.citations || []).forEach((citation, index) => {
        const item = document.createElement("li");
        const details = document.createElement("details");
        const summary = document.createElement("summary");
        const score = typeof citation.score === "number" ? citation.score.toFixed(3) : citation.score;
        summary.textContent =
          "[" + (index + 1) + "] " +
          (citation.filename || "") +
          " · chunk " + citation.chunkIndex +
          " · score " + score +
          (citation.title ? " · " + citation.title : "");
        const pre = document.createElement("pre");
        pre.textContent = citation.text || "";
        details.append(summary, pre);
        item.appendChild(details);
        citationList.appendChild(item);
      });
      answerArea.hidden = false;
      askHint.hidden = true;
      setStatus(askStatus, "完成", "ok");
    } catch (error) {
      setStatus(askStatus, error.message || "提问失败", "error");
    } finally {
      askBtn.disabled = false;
    }
  });

  refreshBtn.addEventListener("click", () => {
    loadDocs().catch((error) => setStatus(uploadStatus, error.message || "刷新失败", "error"));
  });

  loadDocs().catch((error) => setStatus(uploadStatus, error.message || "无法加载文档列表", "error"));
})();
