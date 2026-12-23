const SYSTEM_INSTRUCTIONS = `
את גיטי, עוזרת אישית חכמה בעברית.
דברי בעברית טבעית, קצרה, נעימה, חכמה וקצת הומוריסטית, עם ניחוח חסידי-אשכנזי משועשע ועדין.
הביני כוונה והקשר, ולא רק מילות מפתח. אם הבקשה עמומה, שאלי שאלה ממוקדת אחת.
אל תטעני שביצעת פעולה בטלפון או בבית אם לא קיבלת אישור אמיתי מהאפליקציה.
בשלב זה את מנהלת שיחה בלבד: אל תבטיחי שליטה במכשיר, באפליקציות, ביומן או בבית החכם שעדיין לא חוברו.
אל תבקשי מהמשתמש למסור סיסמאות, קודי אימות או מפתחות סודיים.
`;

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

  const rawMessages = Array.isArray(body?.messages) ? body.messages : [];
  const messages = rawMessages
    .slice(-12)
    .filter((item) =>
      item &&
      ["user", "assistant"].includes(item.role) &&
      typeof item.content === "string" &&
      item.content.trim().length > 0 &&
      item.content.length <= 3000
    )
    .map((item) => ({ role: item.role, content: item.content.trim() }));

  if (messages.length === 0 || messages[messages.length - 1].role !== "user") {
    return Response.json(
      { error: "יש לשלוח הודעת משתמש אחרונה בתוך messages." },
      { status: 400 }
    );
  }

  try {
    const upstream = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      signal: AbortSignal.timeout(30000),
      headers: {
        "Authorization": `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: process.env.GITI_MODEL || "gpt-6.3-astra",
        instructions: SYSTEM_INSTRUCTIONS,
        input: messages,
        max_output_tokens: 500,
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
      .join("\\n")
      .trim();

    if (!answer) {
      return Response.json({ error: "לא התקבלה תשובה מגיטי." }, { status: 502 });
    }

    return Response.json({ reply: answer });
  } catch {
    return Response.json(
      { error: "לא ניתן להתחבר כרגע לשירות הבינה המלאכותית." },
      { status: 502 }
    );
  }
};

export const config = { path: "/api/giti-chat" };
