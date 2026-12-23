package com.liger.loader.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.liger.loader.R;

import java.util.Random;

/**
 * Liger Loader 3D animated background.
 *
 * Renders a BGMI-style battlefield atmosphere with:
 *  - animated perspective floor grid
 *  - three rotating 3D energy rings
 *  - rising red sparks
 *  - the Liger logo with a smooth pseudo-3D tilt
 *
 * Pure Canvas rendering, no video or external animation library required.
 */
public class Liger3DBackgroundView extends View {

    private static final int SPARK_COUNT = 42;

    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLogoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Matrix mLogoMatrix = new Matrix();
    private final float[] mSrc = new float[8];
    private final float[] mDst = new float[8];
    private final float[] mSparks = new float[SPARK_COUNT * 4];
    private final Random mRandom = new Random();

    private Bitmap mLogo;
    private long mStartTime;
    private int mWidth;
    private int mHeight;
    private float mOffsetX;
    private float mOffsetY;
    private boolean mRunning;

    public Liger3DBackgroundView(Context context) {
        super(context);
        init();
    }

    public Liger3DBackgroundView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public Liger3DBackgroundView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        mRingPaint.setStyle(Paint.Style.STROKE);
        mSparkPaint.setStyle(Paint.Style.FILL);
        mLinePaint.setColor(Color.parseColor("#FF2A0B0B"));
        mSparkPaint.setColor(Color.parseColor("#FFFF3B17"));
        mLogoPaint.setAlpha(225);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mStartTime = System.currentTimeMillis();
        mRunning = true;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        mRunning = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mWidth = w;
        mHeight = h;
        for (int i = 0; i < SPARK_COUNT; i++) {
            int base = i * 4;
            mSparks[base] = mRandom.nextFloat() * w;
            mSparks[base + 1] = mRandom.nextFloat() * h;
            mSparks[base + 2] = 0.4f + mRandom.nextFloat() * 1.6f;
            mSparks[base + 3] = 1.5f + mRandom.nextFloat() * 3.5f;
        }
        if (mLogo != null) mLogo.recycle();
        Bitmap raw = BitmapFactory.decodeResource(getResources(), R.drawable.app_logo);
        if (raw != null) {
            int size = Math.max(96, Math.min(w, h) / 2);
            float ratio = (float) raw.getWidth() / raw.getHeight();
            int bw = ratio >= 1f ? size : Math.max(96, (int) (size * ratio));
            int bh = ratio >= 1f ? Math.max(96, (int) (size / ratio)) : size;
            mLogo = Bitmap.createScaledBitmap(raw, bw, bh, true);
            raw.recycle();
            mSrc[2] = mLogo.getWidth();
            mSrc[5] = mLogo.getHeight();
            mSrc[4] = mLogo.getWidth();
            mSrc[7] = mLogo.getHeight();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mWidth == 0 || mHeight == 0) return;

        long t = System.currentTimeMillis() - mStartTime;
        float cx = mWidth * 0.5f + mOffsetX;
        float cy = mHeight * 0.52f + mOffsetY;

        drawBackdrop(canvas, cx, cy);
        drawGrid(canvas, cx, cy, t);
        drawRings(canvas, cx, cy, t);
        drawSparks(canvas, t);
        drawLogo(canvas, cx, cy, t);

        if (mRunning) postInvalidateOnAnimation();
    }

    private void drawBackdrop(Canvas canvas, float cx, float cy) {
        int radius = Math.max(mWidth, mHeight);
        RadialGradient gradient = new RadialGradient(
                cx, cy, radius * 0.12f,
                Color.parseColor("#4A0A0C"),
                Color.parseColor("#030305"),
                Shader.TileMode.CLAMP);
        mFillPaint.setShader(gradient);
        canvas.drawRect(0, 0, mWidth, mHeight, mFillPaint);
        mFillPaint.setShader(null);
    }

    private void drawGrid(Canvas canvas, float cx, float cy, long t) {
        float horizon = cy - mHeight * 0.16f;
        for (int i = -9; i <= 9; i++) {
            float bottomX = cx + i * mWidth * 0.14f;
            mLinePaint.setAlpha(48);
            mLinePaint.setStrokeWidth(1.6f);
            canvas.drawLine(cx + i * 5f, horizon, bottomX, mHeight, mLinePaint);
        }
        float offset = (t * 0.00006f) % 1f;
        for (int i = 0; i < 15; i++) {
            float f = (i + offset) / 15f;
            float y = horizon + (mHeight - horizon) * f * f;
            mLinePaint.setAlpha((int) (26 + 110 * f));
            mLinePaint.setStrokeWidth(1f + f * 2f);
            canvas.drawLine(0, y, mWidth, y, mLinePaint);
        }
    }

    private void drawRings(Canvas canvas, float cx, float cy, long t) {
        for (int i = 0; i < 3; i++) {
            canvas.save();
            canvas.translate(cx, cy);
            float direction = (i == 1) ? -1f : 1f;
            canvas.rotate(direction * (t * 0.014f) + i * 55f);
            canvas.scale(1f, 0.26f + i * 0.07f);
            mRingPaint.setColor(i == 1 ? Color.parseColor("#FFFF6A25") : Color.parseColor("#FFE11B1B"));
            mRingPaint.setAlpha(105 - i * 22);
            mRingPaint.setStrokeWidth(4f - i * 0.8f);
            float radius = mHeight * (0.21f + i * 0.085f);
            canvas.drawCircle(0f, 0f, radius, mRingPaint);
            canvas.restore();
        }
    }

    private void drawSparks(Canvas canvas, long t) {
        float speedScale = 0.035f + (t % 6000) / 6000f * 0.02f;
        for (int i = 0; i < SPARK_COUNT; i++) {
            int base = i * 4;
            float y = mSparks[base + 1] - mSparks[base + 2] * speedScale * 16f;
            if (y < -10f) {
                y = mHeight + 10f;
                mSparks[base] = mRandom.nextFloat() * mWidth;
            }
            mSparks[base + 1] = y;
            mSparkPaint.setAlpha(70 + (int) (mSparks[base + 3] * 22));
            canvas.drawCircle(mSparks[base], y, mSparks[base + 3], mSparkPaint);
        }
    }

    private void drawLogo(Canvas canvas, float cx, float cy, long t) {
        if (mLogo == null) return;
        float angle = (float) Math.sin(t / 950.0) * 0.6f;
        float halfW = mLogo.getWidth() * (0.58f + 0.42f * (float) Math.cos(angle)) * 0.5f;
        float halfH = mLogo.getHeight() * 0.5f;
        float top = cy - halfH;
        float bottom = cy + halfH;

        mFillPaint.setShader(null);
        mFillPaint.setColor(Color.parseColor("#33FF1A1A"));
        canvas.drawCircle(cx, cy, Math.max(halfW, halfH) * 1.5f, mFillPaint);

        mDst[0] = cx - halfW;
        mDst[1] = top;
        mDst[2] = cx + halfW;
        mDst[3] = top;
        mDst[4] = cx + halfW;
        mDst[5] = bottom;
        mDst[6] = cx - halfW;
        mDst[7] = bottom;
        mLogoMatrix.setPolyToPoly(mSrc, 0, mDst, 0, 4);
        canvas.drawBitmap(mLogo, mLogoMatrix, mLogoPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                mOffsetX = (event.getX() - mWidth * 0.5f) * 0.04f;
                mOffsetY = (event.getY() - mHeight * 0.5f) * 0.04f;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mOffsetX = 0f;
                mOffsetY = 0f;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
