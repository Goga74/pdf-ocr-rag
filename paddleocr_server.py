from flask import Flask, request, jsonify
from paddleocr import PaddleOCR
import base64
import io
from PIL import Image
import numpy as np

app = Flask(__name__)
print("Initializing PaddleOCR...")
ocr = PaddleOCR(use_angle_cls=True, lang='en', show_log=False)
print("PaddleOCR ready!")

@app.route('/', methods=['GET'])
def health():
    return jsonify({"status": "ok"})

@app.route('/predict/ocr_system', methods=['POST'])
def ocr_predict():
    try:
        data = request.json
        images = data.get('images', [])
        
        results = []
        for img_base64 in images:
            img_data = base64.b64decode(img_base64)
            image = Image.open(io.BytesIO(img_data))
            img_array = np.array(image)
            
            result = ocr.ocr(img_array, cls=True)
            
            texts = []
            if result and result[0]:
                for line in result[0]:
                    texts.append({'text': line[1][0]})
            
            results.append({'data': texts})
        
        return jsonify({'results': results})
    
    except Exception as e:
        print(f"Error: {e}")
        return jsonify({'error': str(e)}), 500

if __name__ == '__main__':
    print("Starting PaddleOCR server on http://localhost:8866")
    app.run(host='0.0.0.0', port=8866, debug=False)
