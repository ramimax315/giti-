export default async (request) => {
  if (request.method !== "POST") {
    return Response.json({ error: "Method not allowed" }, { status: 405 });
  }

  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) {
    return Response.json(
      { error: "גיטי עדיין לא חוברה למפתח AI. יש להגדיר מפתח מאובטח בשרת." },
      { status: 503 }
    );
  }

  let body;
  try {
    body = await request.json();
  } catch {
    return Response.json({ error: "בקשה לא תקינה." }, { status: 400 });
  }

  const message = typeof body?.message === "string" ? body.message.trim() : "";
  if (!message || message.length > 3000) {
    return Response.json(
      { error: "יש לשלוח הודעה באורך 1 עד 3000 תווים." },
      { status: 400 }
    );
  }

  try {
    const upstream = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: "gpt-6.3-astra",
        instructions:
          "את גיטי, עוזרת אישית בעברית. דברי בעברית טבעית, קצרה, נעימה, חכמה וקצת הומוריסטית, עם ניחוח חסידי-אשכנזי משועשע אך בלי להגזים. עני ישירות. אל תטעני שביצעת פעולה בטלפון או בבית אם לא נשלחה אלייך תוצאת ביצוע מאומתת. כשצריך פעולה במכשיר, הסבירי לגיטי המקומית איזו פעולה לבקש.",
        input: message,
        store: false
      })
    });

    const data = await upstream.json();
    if (!upstream.ok) {
      return Response.json(
        { error: "שירות הבינה המלאכותית לא אישר את הבקשה.", status: upstream.status },
        { status: upstream.status === 429 ? 429 : 502 }
      );
    }

    const answer = (data.output || [])
      .filter((item) => item.type === "message")
      .flatMap((item) => item.content || [])
      .filter((part) => part.type === "output_text")
      .map((part) => part.text)
      .join("\n")
      .trim();

    if (!answer) {
      return Response.json({ error: "לא התקבלה תשובה מגיטי." }, { status: 502 });
    }

    return Response.json({ reply: answer });
  } catch {
    return Response.json({ error: "לא ניתן להתחבר כרגע לשירות הבינה המלאכותית." }, { status: 502 });
  }
};

export const config = { path: "/api/giti-chat" };
