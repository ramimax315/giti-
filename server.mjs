import http from "node:http";

const SYSTEM_INSTRUCTIONS = `
את גיטי, עוזרת אישית חכמה בעברית.
דברי בעברית טבעית, קצרה, נעימה, חכמה וקצת הומוריסטית, עם ניחוח חסידי-אשכנזי משועשע ועדין.
הביני כוונה והקשר, ולא רק מילות מפתח. אם הבקשה עמומה, שאלי שאלה ממוקדת אחת.
אל תטעני שביצעת פעולה בטלפון או בבית אם לא קיבלת אישור אמיתי מהאפליקציה.
בשלב זה את מנהלת שיחה בלבד: אל תבטיחי שליטה במכשיר, באפליקציות, ביומן או בבית החכם שעדיין לא חוברו.
אל תבקשי מהמשתמש למסור סיסמאות, קודי אימות או מפתחות סודיים.
`;

const server = http.createServer(async (req, res) => {
  const send = (status, data) => {
    res.writeHead(status, {
      "Content-Type": "application/json; charset=utf-8",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Content-Type",
      "Access-Control-Allow-Methods": "POST, GET, OPTIONS"
    });
    res.end(JSON.stringify(data));
  };

  if (req.method === "OPTIONS") return send(204, {});
  if (req.method === "GET" && req.url === "/health") {
    return send(200, {
      ok: true,
      service: "giti-api",
      provider: "groq",
      model: process.env.GITI_MODEL || "openai/gpt-oss-120b",
      configured: Boolean(process.env.GROQ_API_KEY)
    });
  }
  if (req.method !== "POST" || req.url !== "/api/giti-chat") return send(404, { error: "Not found" });

  const apiKey = process.env.GROQ_API_KEY;
  if (!apiKey) return send(503, {
    error: "גיטי מוכנה, אבל חסר מפתח Groq חינמי בשרת. אין צורך במפתח או בחיוב של OpenAI.",
    code: "missing_groq_api_key"
  });

  let raw = "";
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 50000) return send(413, { error: "הבקשה גדולה מדי.", code: "request_too_large" });
  }

  let body;
  try { body = JSON.parse(raw); } catch { return send(400, { error: "בקשה לא תקינה.", code: "invalid_json" }); }

  const messages = (Array.isArray(body?.messages) ? body.messages : [])
    .slice(-12)
    .filter((item) => item && ["user", "assistant"].includes(item.role) &&
      typeof item.content === "string" && item.content.trim() && item.content.length <= 3000)
    .map((item) => ({ role: item.role, content: item.content.trim() }));

  if (!messages.length || messages[messages.length - 1].role !== "user") {
    return send(400, { error: "יש לשלוח הודעת משתמש אחרונה בתוך messages.", code: "invalid_messages" });
  }

  try {
    const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      signal: AbortSignal.timeout(30000),
      headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: process.env.GITI_MODEL || "openai/gpt-oss-120b",
        messages: [{ role: "system", content: SYSTEM_INSTRUCTIONS }, ...messages],
        max_tokens: 700,
        temperature: 0.7,
        stream: false
      })
    });

    const data = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      const providerCode = data?.error?.code || data?.error?.type || "provider_error";
      console.error("Groq request failed", { status: upstream.status, code: providerCode });
      if (upstream.status === 429) return send(429, {
        code: "groq_rate_limited",
        error: "גיטי הגיעה כרגע למכסת השימוש החינמית. המכסה מתחדשת לפי תנאי השירות; נסו שוב מאוחר יותר."
      });
      if (upstream.status === 401 || upstream.status === 403) return send(502, {
        code: "groq_key_rejected",
        error: "מפתח Groq נדחה או שאין לו הרשאה. יש לבדוק את המפתח השמור בשרת."
      });
      if (upstream.status === 404) return send(502, {
        code: "groq_model_not_found",
        error: "מודל גיטי אינו זמין כרגע אצל ספק ה-AI."
      });
      return send(502, { code: "groq_upstream_error", error: "שירות הבינה המלאכותית לא אישר את הבקשה.", status: upstream.status });
    }

    const answer = data?.choices?.[0]?.message?.content?.trim();
    if (!answer) return send(502, { code: "empty_ai_response", error: "לא התקבלה תשובה מגיטי." });
    return send(200, { reply: answer });
  } catch (error) {
    console.error("Giti API network error", error?.name || "unknown");
    return send(502, { code: "api_connection_error", error: "לא ניתן להתחבר כרגע לשירות הבינה המלאכותית." });
  }
});

const port = Number(process.env.PORT || 3000);
server.listen(port, "0.0.0.0", () => console.log(`Giti API listening on ${port}`));
