from flask import Flask, request, jsonify
import base64
import io
from PIL import Image
import numpy as np
import easyocr

app = Flask(__name__)
print('Initializing EasyOCR...')
reader = easyocr.Reader(['en'], gpu=False)
print('EasyOCR ready!')

@app.route('/', methods=['GET'])
def health():
    return jsonify({'status': 'ok'})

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
            
            result = reader.readtext(img_array)
            
            texts = []
            for detection in result:
                text = detection[1]
                texts.append({'text': text})
            
            results.append({'data': texts})
        
        return jsonify({'results': results})
    
    except Exception as e:
        print(f'Error: {e}')
        return jsonify({'error': str(e)}), 500

if __name__ == '__main__':
    print('Starting OCR server on http://localhost:8866')
    app.run(host='0.0.0.0', port=8866, debug=False)
