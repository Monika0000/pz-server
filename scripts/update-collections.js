// Правит коллекции Steam. Список изменений подставляет update-collections.cmd. Запускать в консоли браузера (F12) на странице steamcommunity.com, где вы вошли в аккаунт.
// Отправляет тот же запрос, что и кнопка "Добавить в коллекцию", по одному на мод. Другие коллекции не трогает.
(async () => {
  const jobs = /*JOBS*/[];
  const failed = [];
  const send = async (job, item, action) => {
    const body = new URLSearchParams({ sessionID: g_sessionID, publishedfileid: item });
    body.set(`collections[${job.collection}][${action}]`, "true");
    body.set(`collections[${job.collection}][title]`, job.title);
    const response = await fetch("https://steamcommunity.com/sharedfiles/ajaxaddtocollections", { method: "POST", body, credentials: "include" });
    if (!response.ok) failed.push(`${action} ${item}: HTTP ${response.status}`);
    console.log(`${job.title}: ${action} ${item} -> ${response.status}`);
    if (response.status === 429) throw new Error("Steam просит подождать. Запустите скрипт ещё раз через несколько минут.");
    await new Promise(resolve => setTimeout(resolve, 700));
  };
  for (const job of jobs) {
    for (const item of job.add) await send(job, item, "add");
    for (const item of job.remove) await send(job, item, "remove");
  }
  console.log(failed.length ? "Не получилось:\n" + failed.join("\n") : "Готово, ошибок нет.");
})();
