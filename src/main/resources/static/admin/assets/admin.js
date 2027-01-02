const api = "/api/v1/admin";
const loginPage = "/admin/login.html";
const passwordPage = "/admin/change-password.html";
const $ = (id) => document.getElementById(id);
const form = document.querySelector("form");
const types = { INQUIRY: "일반 문의", BUG: "버그 신고", SUGGESTION: "제안", AWKWARD: "어색한 답글", PRAISE: "칭찬" };
const statuses = { RECEIVED: "접수", ANSWERED: "답변 완료", APPLIED: "반영 완료" };
const reproduction = { YES: "재현됨", NO: "재현 안 됨", UNKNOWN: "모름" };
const reasons = { STIFF: "딱딱함", INCORRECT: "틀린 내용", LONG: "너무 긺", MISSING_STORE: "가게 정보 누락", OTHER: "기타" };

function message(value, error = false) {
  const target = document.querySelector("dialog[open] [role=status]") ?? $("message");
  target.textContent = value;
  target.classList.toggle("error", error);
}

async function request(path, body, { redirect = true } = {}) {
  const options = { headers: { Accept: "application/json" } };
  if (body !== undefined) {
    const csrf = await request("/auth/csrf", undefined, { redirect: false });
    options.method = "POST";
    options.headers[csrf.headerName] = csrf.token;
    if (body instanceof URLSearchParams) {
      options.body = body;
    } else {
      options.headers["Content-Type"] = "application/json";
      options.body = JSON.stringify(body);
    }
  }
  const response = await fetch(api + path, options);
  if (redirect && response.status === 401) {
    location.replace(loginPage);
    throw new Error("다시 로그인해 주세요.");
  }
  if (response.status === 204) return;
  const result = await response.json();
  if (!response.ok) {
    const fields = result.code === "COMMON_INVALID_INPUT" ? Object.values(result.data ?? {}) : [];
    const error = new Error(fields[0] || result.message);
    error.status = response.status;
    throw error;
  }
  return result.data;
}

function badge(element, status) {
  element.className = "status " + status;
  element.textContent = statuses[status];
  return element;
}

function updateCounts() {
  document.querySelectorAll("[data-count]").forEach((count) => {
    const field = $(count.dataset.count);
    count.textContent = field.value.length + " / " + field.maxLength + "자";
  });
}

function onSubmit(action) {
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = form.querySelector("button");
    const label = button.textContent;
    button.disabled = true;
    button.textContent = "처리 중…";
    message("");
    try {
      await action(new FormData(form));
    } catch (error) {
      message(error.message, true);
    } finally {
      button.disabled = false;
      button.textContent = label;
    }
  });
}

function goToAdmin({ temp }) {
  location.replace(temp ? passwordPage : "/admin/");
}

function login() {
  if (new URLSearchParams(location.search).has("passwordChanged")) {
    message("비밀번호를 변경했습니다. 새 비밀번호로 로그인해 주세요.");
  }
  request("/auth/session", undefined, { redirect: false }).then(goToAdmin).catch((error) => {
    if (error.status !== 401) message(error.message, true);
  });
  onSubmit(async (fields) => {
    try {
      goToAdmin(await request("/auth/login", new URLSearchParams(fields), { redirect: false }));
    } catch (error) {
      if (error.status === 401) throw new Error("아이디 또는 비밀번호를 확인해 주세요.");
      throw error;
    }
  });
}

function password() {
  onSubmit(async (fields) => {
    const newPassword = fields.get("newPassword");
    if (newPassword !== fields.get("confirmation")) {
      throw new Error("새 비밀번호와 확인 값이 다릅니다.");
    }
    await request("/auth/password", { newPassword });
    location.replace(loginPage + "?passwordChanged=1");
  });
}

function date(value) {
  return new Intl.DateTimeFormat("ko-KR", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
}

function feedbacks() {
  let page = 0;
  let hasNextPage = false;
  let lastLoad = 0;
  const previous = $("previous");
  const next = $("next");
  const ariaSorts = { LATEST: "descending", OLDEST: "ascending", UNANSWERED: "other", TYPE: "other" };
  const headers = document.querySelectorAll("[data-sort]");
  const savedSort = new URLSearchParams(location.search).get("sort");
  let sort = Object.hasOwn(ariaSorts, savedSort) ? savedSort : "LATEST";
  function showSort() {
    headers.forEach((header) => {
      const active = header.dataset.sort === (sort === "OLDEST" ? "LATEST" : sort);
      if (active) header.parentElement.ariaSort = ariaSorts[sort];
      else header.parentElement.removeAttribute("aria-sort");
    });
  }
  async function load(target) {
    // 정렬을 빠르게 바꿔도 마지막 요청의 결과만 보여준다.
    const current = ++lastLoad;
    previous.disabled = true;
    next.disabled = true;
    message("문의를 불러오는 중입니다.");
    try {
      const { items, hasNext } = await request("/feedbacks?page=" + target + "&sort=" + sort);
      if (current !== lastLoad) return;
      page = target;
      hasNextPage = hasNext;
      $("feedbacks").replaceChildren(...items.map((item) => {
        const row = document.createElement("tr");
        const label = item.title || types[item.type];
        const link = document.createElement("a");
        link.href = "/admin/pages/feedback-detail.html?id=" + item.id;
        link.textContent = label;
        [item.id, badge(document.createElement("span"), item.status), link, types[item.type], date(item.createdAt)].forEach((value) => {
          row.insertCell().append(value);
        });
        link.parentElement.className = "main";
        return row;
      }));
      const empty = items.length === 0 && page === 0;
      $("empty").hidden = !empty;
      $("feedback-panel").hidden = empty;
      $("page-number").textContent = (page + 1) + " 페이지";
      message(items.length || empty ? "" : "표시할 문의가 없습니다.");
    } catch (error) {
      if (current === lastLoad) message(error.message, true);
    } finally {
      if (current === lastLoad) {
        previous.disabled = page === 0;
        next.disabled = !hasNextPage;
      }
    }
  }
  previous.addEventListener("click", () => load(page - 1));
  next.addEventListener("click", () => load(page + 1));
  headers.forEach((header) => header.addEventListener("click", () => {
    const next = header.dataset.sort;
    sort = next === "LATEST" && sort === "LATEST" ? "OLDEST" : next;
    showSort();
    // 상세를 보고 뒤로 와도 고른 정렬을 유지한다.
    history.replaceState(null, "", "?sort=" + sort);
    load(0);
  }));
  showSort();
  load(0);
}

async function detail() {
  const id = new URLSearchParams(location.search).get("id");
  if (!id || !/^[1-9][0-9]{0,18}$/.test(id)) {
    throw new Error("문의 번호를 확인해 주세요.");
  }
  async function load() {
    const data = await request("/feedbacks/" + id);
    const item = data.summary;
    $("title").textContent = item.title || types[item.type];
    badge($("status"), item.status);
    $("content").textContent = data.content ?? "내용 없이 보낸 문의입니다.";
    const metadata = $("metadata");
    metadata.replaceChildren();
    const fields = [
      ["ID", item.id], ["회원 번호", item.memberId], ["유형", types[item.type]],
      ["접수일", date(item.createdAt)],
      ["재현 여부", reproduction[data.reproduction]], ["어색한 이유", reasons[data.reason]],
      ["앱 버전", data.appVersion], ["기기", data.device],
      ["답변일", data.answeredAt && date(data.answeredAt)],
    ];
    for (const [label, value] of fields) {
      if (value == null) continue;
      const term = document.createElement("dt");
      const definition = document.createElement("dd");
      term.textContent = label;
      definition.textContent = value;
      const entry = document.createElement("div");
      entry.append(term, definition);
      metadata.append(entry);
    }
    $("attachments").replaceChildren(...data.imagePositions.map((position) => {
      const entry = document.createElement("li");
      const link = document.createElement("a");
      link.href = api + "/feedbacks/" + id + "/images/" + position;
      link.textContent = "첨부 사진 " + position + " 다운로드";
      entry.append(link);
      return entry;
    }));
    $("saved-answer").textContent = data.answer ?? "";
    $("saved-answer").hidden = !data.answer;
    form.hidden = item.status !== "RECEIVED" || Boolean(data.answer);
    $("detail").hidden = false;
    $("answer-panel").hidden = form.hidden && !data.answer;
  }
  await load();
  message("");
  onSubmit(async (fields) => {
    await request("/feedbacks/" + id + "/answer", { answer: fields.get("answer") });
    form.hidden = true;
    message("답변을 등록했습니다.");
    try {
      await load();
    } catch (error) {
      message("답변은 등록됐습니다. 화면을 갱신하려면 페이지를 새로고침해 주세요.");
    }
  });
}

function notice() {
  const dialog = $("notice-dialog");
  async function loadNotices() {
    try {
      const items = await request("/service-notices");
      $("notices").replaceChildren(...items.map((item) => {
        const row = document.createElement("tr");
        const open = document.createElement("button");
        open.textContent = item.title;
        open.addEventListener("click", () => {
          $("view-title").textContent = item.title;
          $("view-info").textContent = "ID " + item.id + " · " + date(item.createdAt) + " · 받은 회원 " + item.recipients + "명";
          $("view-description").textContent = item.description;
          $("notice-view").showModal();
        });
        [item.id, open, item.description, item.recipients + "명", date(item.createdAt)].forEach((value) => {
          row.insertCell().append(value);
        });
        row.cells[1].className = "notice-title";
        row.cells[2].className = "main";
        return row;
      }));
      $("notice-table").hidden = items.length === 0;
      $("notices-empty").textContent = items.length ? "" : "아직 보낸 공지가 없습니다.";
    } catch (error) {
      $("notices-empty").textContent = "보낸 공지를 불러오지 못했습니다. 새로고침해 주세요.";
    }
  }
  loadNotices();
  $("open-notice").addEventListener("click", () => {
    message("");
    dialog.showModal();
    message("");
  });
  $("close-notice").addEventListener("click", () => dialog.close());
  $("close-view").addEventListener("click", () => $("notice-view").close());
  // 안에서 글자를 끌어 선택하다 밖에서 놓아도 닫히지 않도록, 누른 위치로 판단한다.
  document.querySelectorAll("dialog").forEach((popup) => popup.addEventListener("mousedown", (event) => {
    const box = popup.getBoundingClientRect();
    const inside = event.clientX >= box.left && event.clientX <= box.right
      && event.clientY >= box.top && event.clientY <= box.bottom;
    if (event.target === popup && !inside) popup.close();
  }));
  onSubmit(async (fields) => {
    if (!window.confirm("현재 가입한 모든 회원에게 공지를 등록할까요?")) return;
    const { recipients } = await request("/service-notices", Object.fromEntries(fields));
    form.reset();
    updateCounts();
    dialog.close();
    message("회원 " + recipients + "명에게 공지를 등록했습니다.");
    await loadNotices();
  });
}

$("logout")?.addEventListener("click", async () => {
  try {
    await request("/auth/logout", null);
    location.replace(loginPage);
  } catch (error) {
    message(error.message, true);
  }
});

form?.addEventListener("input", updateCounts);
updateCounts();

const pages = { login, password, feedbacks, detail, notice };
Promise.resolve().then(pages[document.body.dataset.page]).catch((error) => message(error.message, true));
