const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";

/**
 * Same-origin relay for the website contact form, for the same reason as /api/visit: customer sites run on many
 * host names, so the browser talks to its own host and this route forwards to the platform API (no CORS needed).
 */
export async function POST(req: Request) {
  let body: { subdomain?: unknown; name?: unknown; contact?: unknown; message?: unknown; website?: unknown } = {};
  try {
    body = await req.json();
  } catch {
    return Response.json({ code: "INVALID_ENQUIRY", message: "Please fill in the form and try again." }, { status: 400 });
  }
  if (typeof body.subdomain !== "string" || body.subdomain.length === 0 || body.subdomain.length > 40) {
    return Response.json({ code: "NOT_FOUND", message: "We couldn't find that website." }, { status: 404 });
  }
  try {
    const res = await fetch(`${API}/api/v1/public/sites/${encodeURIComponent(body.subdomain)}/enquiries`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Forwarded-For": req.headers.get("x-forwarded-for") ?? "",
      },
      body: JSON.stringify({
        name: body.name,
        contact: body.contact,
        message: body.message,
        website: body.website,
      }),
    });
    const text = await res.text();
    return new Response(text || null, {
      status: res.status,
      headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
    });
  } catch {
    return Response.json(
      { code: "UNAVAILABLE", message: "We couldn't send your message. Please try again in a moment." },
      { status: 502 },
    );
  }
}
