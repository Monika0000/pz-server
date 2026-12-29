// Заполняет коллекцию Steam. Запускать в консоли браузера (F12) на странице steamcommunity.com, где вы вошли в аккаунт.
// Отправляет тот же запрос, что и кнопка "Добавить в коллекцию", по одному на мод. Другие коллекции не трогает.
(async () => {
  const jobs = [
    { collection: "3865899251", title: "Monika's Server! | Server Mods", add: ["3543229299", "3619862853", "3809306528", "3624971238", "3077900375", "2896041179", "3342191739", "3813908957", "3815686260", "3796750635", "3815014026", "3819018807", "3821900767", "3812612054", "2478247379", "3026723485", "2991201484", "3631989559", "3756938756", "2873290424", "3253385114", "3726526329", "3320947974", "3684254299", "3379334330", "2805630347", "2566953935", "3052360250", "3570973322", "3110913021", "3539691958", "3504401781", "2642541073", "2962175696", "3287727378", "3152529790", "2846036306", "2969343830", "3073430075", "3001592312", "3670064951", "3330403100", "2625625421", "3436499337", "3501302358", "3740300378", "3783874874", "3785695033", "3781616141", "3387957272", "3642084851", "3775549570", "3387539308", "3779164273", "2956146279", "3833394051", "3663625294", "3457132019", "3531611692", "3270190005", "3401134276", "3783094058", "3813857786", "3824459820", "3761077099", "3456675747", "3461415167", "3834668005", "3837839594", "3835182791", "2503622437", "3577100076", "3815631078", "2313387159"], remove: [] },
    { collection: "3865900491", title: "Monika's Server! | Client Mods (Viewpoint)", add: ["3619862853", "3809306528"], remove: ["3171167894"] },
  ];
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
