/* global __UNICORE_IS_PROD__ */
import { getAI, getGenerativeModel, GoogleAIBackend } from 'firebase/ai';
import { formatAiReadableText, UserValidationError } from '../security/validators';

const SYSTEM_INSTRUCTION =
  'You are UniCore Academic Tutor. Give clear, concise, practical study answers in the user language (Arabic if prompted in Arabic or requested). When uploaded course files (PDFs, images, or notes) are attached, ALWAYS treat those attached files as the primary authoritative source and extract explanations directly from their contents. CRITICAL FORMATTING RULE: Never output raw LaTeX, TeX dollar signs ($ or $$), backslashes (such as \\Omega, \\frac, \\text, \\times), or raw Markdown clutter (### or **). Always write math expressions using clear Unicode symbols (Ω, ×, ÷, =, √, ², ³, °) and simple bullet points (•) so students can read equations effortlessly.';

function buildMultimodalParts({ prompt, language, materials = [], catalogSummary = '' }) {
  const parts = [];
  const textBlocks = [];

  if (materials.length > 0) {
    textBlocks.push(
      language === 'ARABIC'
        ? 'اعتمد أولاً وبشكل أساسي على الملفات والمواد الدراسية المرفقة أدناه لاستخراج الشرح والتعريفات والأمثلة المطلوبة مباشرة من محتواها، واذكر اسم المصدر في إجابتك. إذا لم تجد الجزئية داخل الملف وضّح ذلك بوضوح.'
        : 'Base your explanation primarily on the uploaded course materials attached below. Extract definitions, laws, and examples directly from these files and cite the source file name. If the topic is not covered inside the file, say so clearly.'
    );

    for (const part of materials) {
      if (part.base64 && part.mimeType) {
        parts.push({
          inlineData: {
            data: part.base64,
            mimeType: part.mimeType
          }
        });
        textBlocks.push(`[Attached File: ${part.sourceLabel}]`);
      }
      if (part.extractedText) {
        textBlocks.push(`<uploaded_file_text name="${part.sourceLabel}">\n${part.extractedText}\n</uploaded_file_text>`);
      }
      if (part.courseSummary) {
        textBlocks.push(`<course_info name="${part.sourceLabel}">\n${part.courseSummary}\n</course_info>`);
      }
    }
  } else if (catalogSummary) {
    textBlocks.push(`<available_uploaded_library>\n${catalogSummary}\n</available_uploaded_library>`);
    textBlocks.push(
      language === 'ARABIC'
        ? '(لم يطابق السؤال ملفاً محدداً بالاسم؛ إذا طلب الطالب مادة من القائمة أعلاه أرشده لاختيار الملف من القائمة، وأجب على سؤاله الدراسي بشكل عام ومنظم).'
        : '(No exact file name matched the query. Answer helpfully and remind the student they can select a specific file above if needed.)'
    );
  }

  textBlocks.push(
    language === 'ARABIC'
      ? `أجب باللغة العربية الواضحة وبأسلوب تعليمي مختصر ومنظم بدون استخدام رموز LaTeX أو علامات $ أو *** أو ### (استخدم الرموز المباشرة مثل Ω و × و = فقط):\n${prompt}`
      : `Answer clearly without raw LaTeX ($ or $$) or Markdown hashes (### or **). Use clean Unicode symbols (Ω, ×, ÷, √, ², =):\n${prompt}`
  );

  parts.push(textBlocks.join('\n\n'));
  return parts.length === 1 ? parts[0] : parts;
}

export async function askAiTutorStream({
  app,
  config,
  prompt,
  language,
  materials = [],
  catalogSummary = '',
  signal,
  onPartial
}) {
  if (!config?.appId && !app?.options?.appId) {
    throw new UserValidationError(
      language === 'ARABIC'
        ? 'يرجى ضبط معرف التطبيق لتشغيل المساعد الذكي.'
        : 'AI Tutor is not configured yet. Please contact an administrator.'
    );
  }

  const ai = getAI(app, { backend: new GoogleAIBackend() });
  const requestPayload = buildMultimodalParts({ prompt, language, materials, catalogSummary });

  const modelCandidates = ['gemini-3.5-flash-lite', 'gemini-3.8-flash'];
  let lastError = null;

  for (const modelName of modelCandidates) {
    if (signal?.aborted) {
      throw new DOMException('Cancelled', 'AbortError');
    }
    try {
      const model = getGenerativeModel(ai, {
        model: modelName,
        systemInstruction: SYSTEM_INSTRUCTION,
        generationConfig: {
          temperature: 0.35,
          maxOutputTokens: 2560
        }
      });

      const streamResult = await model.generateContentStream(requestPayload);
      let fullText = '';
      for await (const chunk of streamResult.stream) {
        if (signal?.aborted) {
          throw new DOMException('Cancelled', 'AbortError');
        }
        const piece = typeof chunk.text === 'function' ? chunk.text() : '';
        if (piece) {
          fullText += piece;
          onPartial(formatAiReadableText(fullText));
        }
      }

      if (fullText.trim()) {
        return formatAiReadableText(fullText);
      }

      const unary = await model.generateContent(requestPayload);
      const unaryText = unary?.response?.text?.() || '';
      if (unaryText.trim()) {
        const cleaned = formatAiReadableText(unaryText);
        onPartial(cleaned);
        return cleaned;
      }
    } catch (err) {
      if (err?.name === 'AbortError') throw err;
      const msg = String(err?.message || '').toLowerCase();
      if (msg.includes('app check') || msg.includes('401')) {
        if (typeof __UNICORE_IS_PROD__ !== 'undefined' && __UNICORE_IS_PROD__) {
          throw new UserValidationError(
            language === 'ARABIC'
              ? 'تعذر التحقق من صلاحية الوصول للمساعد الذكي حالياً. يرجى تحديث التطبيق أو المحاولة لاحقاً.'
              : 'AI Tutor access check failed. Please refresh or contact an administrator.'
          );
        }
        throw new UserValidationError(
          language === 'ARABIC'
            ? 'خدمة App Check مفعّلة على Firebase AI Logic (خطأ 401). للحل: افتح Firebase Console ← App Check ← تبويب APIs ← اختر Firebase AI Logic واضغط Unenforce، أو أضف Debug Token / reCAPTCHA Key من إعدادات السوبر أدمن.'
            : 'Firebase AI Logic App Check rejected this request (401). Fix: open Firebase Console -> App Check -> APIs -> Firebase AI Logic and click Unenforce, or configure an App Check Debug Token / reCAPTCHA key in Super Admin settings.'
        );
      }
      if (msg.includes('403') || msg.includes('quota') || msg.includes('429')) {
        throw err;
      }
      lastError = err;
    }
  }

  throw lastError || new Error('AI Tutor failed to generate a response.');
}

function parseGeneratedMcqJson(rawText, maxCount) {
  const cleaned = String(rawText || '')
    .trim()
    .replace(/^```json\s*/i, '')
    .replace(/^```\s*/i, '')
    .replace(/```\s*$/i, '')
    .trim();
  const parsed = JSON.parse(cleaned);
  const arr = Array.isArray(parsed)
    ? parsed
    : Array.isArray(parsed?.questions)
      ? parsed.questions
      : [];
  const drafts = [];
  for (const item of arr) {
    if (drafts.length >= maxCount) break;
    const question = formatAiReadableText(String(item?.question || '')).trim().slice(0, 360);
    const options = (Array.isArray(item?.options) ? item.options : [])
      .map((o) => formatAiReadableText(String(o || '')).trim().slice(0, 150))
      .filter(Boolean)
      .slice(0, 4);
    const explanation = formatAiReadableText(String(item?.explanation || '')).trim().slice(0, 360);
    if (question.length < 5 || options.length < 2) continue;
    const rawCorrect = Number(item?.correctIdx);
    const correctIdx = Number.isInteger(rawCorrect)
      ? Math.max(0, Math.min(rawCorrect, options.length - 1))
      : 0;
    drafts.push({
      question,
      options,
      correctIdx,
      explanation: explanation.length >= 2 ? explanation : options[correctIdx]
    });
  }
  return drafts;
}

export async function generateCurriculumChallengeQuestions({
  app,
  config,
  courseTitle,
  courseDescription = '',
  materials = [],
  count = 4,
  language = 'ARABIC',
  signal
}) {
  if (!config?.appId && !app?.options?.appId) {
    throw new UserValidationError(
      language === 'ARABIC'
        ? 'يرجى ضبط معرف التطبيق لتشغيل المساعد الذكي.'
        : 'AI service is not configured yet.'
    );
  }

  const targetCount = Math.max(2, Math.min(6, Number(count) || 4));
  const ai = getAI(app, { backend: new GoogleAIBackend() });

  const parts = [];
  const textBlocks = [];

  for (const part of materials) {
    if (part.base64 && part.mimeType) {
      parts.push({
        inlineData: {
          data: part.base64,
          mimeType: part.mimeType
        }
      });
      textBlocks.push(`[Attached Course File: ${part.sourceLabel}]`);
    }
    if (part.extractedText) {
      textBlocks.push(`<uploaded_file_text name="${part.sourceLabel}">\n${part.extractedText}\n</uploaded_file_text>`);
    }
    if (part.courseSummary) {
      textBlocks.push(`<course_info name="${part.sourceLabel}">\n${part.courseSummary}\n</course_info>`);
    }
  }

  const langLabel = language === 'ARABIC' ? 'Arabic (العربية)' : 'English';
  textBlocks.push(
    `Generate exactly ${targetCount} multiple-choice curriculum questions for the university course "${courseTitle}".\n` +
      (courseDescription ? `Course syllabus/description: ${courseDescription}\n` : '') +
      `Write all fields in ${langLabel}.\n` +
      `CRITICAL RULES:\n` +
      `1) Output ONLY a valid JSON array (no markdown fences, no commentary).\n` +
      `2) Each array object must have exact keys: "question" (string, 10..300 chars), "options" (array of 3 or 4 concise distinct strings), "correctIdx" (integer 0-based index of the single correct option), "explanation" (concise 1-2 sentence explanation of why the answer is correct, 10..320 chars).\n` +
      `3) Never use raw LaTeX ($ or $$ or backslashes); use clean Unicode symbols (Ω, ×, ÷, √, ², =).\n` +
      `4) Base questions directly on the attached course files and syllabus when provided.`
  );
  parts.push(textBlocks.join('\n\n'));
  const requestPayload = parts.length === 1 ? parts[0] : parts;

  const modelCandidates = ['gemini-3.5-flash-lite', 'gemini-3.8-flash'];
  let lastError = null;

  for (const modelName of modelCandidates) {
    if (signal?.aborted) {
      throw new DOMException('Cancelled', 'AbortError');
    }
    try {
      const model = getGenerativeModel(ai, {
        model: modelName,
        systemInstruction: SYSTEM_INSTRUCTION,
        generationConfig: {
          temperature: 0.3,
          maxOutputTokens: 3072,
          responseMimeType: 'application/json'
        }
      });
      const result = await model.generateContent(requestPayload);
      const rawText = result?.response?.text?.() || '';
      const drafts = parseGeneratedMcqJson(rawText, targetCount);
      if (drafts.length > 0) {
        return drafts;
      }
      lastError = new Error('Model returned no valid multiple-choice questions.');
    } catch (err) {
      if (err?.name === 'AbortError') throw err;
      const msg = String(err?.message || '').toLowerCase();
      if (msg.includes('app check') || msg.includes('401')) {
        if (typeof __UNICORE_IS_PROD__ !== 'undefined' && __UNICORE_IS_PROD__) {
          throw new UserValidationError(
            language === 'ARABIC'
              ? 'تعذر التحقق من صلاحية الوصول للمساعد الذكي حالياً.'
              : 'AI access check failed. Please refresh or contact an administrator.'
          );
        }
        throw new UserValidationError(
          language === 'ARABIC'
            ? 'خدمة App Check مفعّلة على Firebase AI Logic (خطأ 401).'
            : 'Firebase AI Logic App Check rejected this request (401).'
        );
      }
      if (msg.includes('403') || msg.includes('quota') || msg.includes('429')) {
        throw err;
      }
      lastError = err;
    }
  }

  throw lastError || new Error('Could not generate curriculum challenge questions.');
}
